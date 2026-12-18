# AUD9 - AI Hub merged audit of 31f00d1 (owner work order 2026-12-18)

Nine AI reviewers audited `claude/kestrel-favorites-suggest` @ 31f00d1 (alpha165 + 3 commits); the AI Hub merged their findings into 22 items (K1-K22).
Each was re-checked in the code before a change was kept (owner's rule: a change stays only if it can really improve the app and cannot break a feature).
Shipped in kestrel-g-v0.3.0-alpha166. Nothing here was run on the tablet.

## Kept (file checked, why it cannot break, cost)
| Item | Where | What changed | Why it is safe | Cost |
| :- | :- | :- | :- | :- |
| K3 | core `backup/BackupCodec.settingTextLimit` | `home_pins` may be 11,000 characters, `keep_sites`/`keep_sites_off` 16,000 (was 200 for all: five pins came back as none) | every other key keeps 200; the file cap (12 MB) and key count stay; old files decode as before | none |
| K3/K5 | app `data/BackupManager.SPECS` | pins and kept-site lists are re-written through their own parsers on restore (`Pins.encode(decode)`, `KeepSites.encode(decode)`); 14 Settings rows that were missing are carried; `vid_picture` 0..`VideoPicture.LAST` (3) | only widens the whitelist; types and ranges still checked; `measure_scroll` stays out on purpose (a measuring switch) | ~1 KB code |
| K4 | gecko `BrowserActivity.afterRestore` | drops the pin cache first, then runs `settingsListener.prefsChanged()` and re-applies Neon, the download speed limit, "slow downloads while browsing" and the release-check job | the same calls the Settings rows make; runs once per restore on the UI thread | one decode of 5 pins |
| K17 | app `update/ReleaseCheckJob.reschedule` | the "Look for updates by itself" switch (Settings and the Updates panel) and a restore reschedule the daily job at once | `schedule` is idempotent (pending job = no-op, off = cancel), runs on the IO lane | one binder call per tap |
| K10 | app `net/NetworkMonitor.setSaver` | listeners are told on the main thread when called from another (a restore runs on the IO lane and threw while touching views) | same-thread callers keep the synchronous behaviour | none |
| K1 | app `download/StreamStoreFiles` | `companionId`/`parentId` saved and read (a picture + sound pair lost its link after a restart) | old records load 0, exactly as before; `restore()` already clears a partner that is gone | ~40 bytes/record |
| K2 | core `media/StreamEngine` | a picture whose bytes are in and that only waits for its sound job does not count against "Downloads at the same time" (`Job.waitingForSound`), and the queue is looked at again | the waiting job moves no bytes; tests `aPairFinishesWithOneSlot` (was a deadlock) and `...WhileAnotherDownloadHoldsTheSecondSlot` | one boolean |
| K6 | core `download/Engine.stored` | every store call (load, insert, save, delete) is guarded: a full disk no longer ends the app; a failed save is redone at the next checkpoint (save = insert or replace) | an unreadable list starts empty, rows are not deleted; test `aFailingStoreNeverCrashes...` | none |
| K16 | core `media/StreamEngine.persist` | the record is copied under the lock the segment writer holds | the lock is reentrant | none |
| K7 | app `download/Notifier.serviceAction` | each per-download Pause/Cancel/Retry PendingIntent carries its own data address (`kestrel-dl://id/action`); Android ignores extras when it matches PendingIntents, so one download's button could act on another | the service reads only action and id | one short string |
| K19 | app `download/Notifier` | Retry only when the engine offers it; a VERIFYING download reads "Finishing…" (was "Downloads paused / Nothing to do") | test `NotifierModelTest` | none |
| K8 | gecko `GeckoEngine.create` | at engine start (no private tab can exist yet) the two Safe Browsing user-pref overrides are cleared, so a kill with a private tab open cannot leave the checks off for good | clearing an unset pref does nothing; same API as `pauseSafeBrowsing` | two calls per process start |
| K9 | core `url/GoogleSuggest.worthAsking` | no suggestion request for a bare IP ("192.168.1.1") or host:port ("localhost:3000", "example.com:8443") | "3.14", "2024", "10:30", "psalm:23" still ask; test `ipAddressesAndHostsWithAPortAreNotSentEither` | none |
| K13 | app `update/UpdateManager.finishDownload` | a release with no published checksum is not installed | every release of ours publishes one (`.github/scripts/publish-release.sh`) | none |
| K14 | app `ui/PinIcons` | no connection: asked again after 2 min (was: next app start); 408/429 count as "no connection" (was a permanent "no icon"); an answer for a pin removed meanwhile is dropped | at most one request per pin per 2 min, only while Home shows its pins | a map of <= 5 entries |
| K15 | app `PinIcons`, `net/GoogleSuggestClient` | User-Agent "Kestrel" (Android's default names the tablet model and build) | the worst case is a letter tile | none |
| K11 | app `ui/SettingsView.screenGone` | the live-diagnostics "Send now" and phone link test show their answer only if the screen still exists (show() on a closed screen threw) | the upload/test itself is untouched | none |
| K12 | gecko `BrowserActivity.restore` | a re-creation (saved state + saved tabs) does not open the link that first started the app again | a link tapped while the app was gone has no saved state; `onNewIntent` untouched | none |
| K18 | gecko `BrowserActivity` history/bookmark list | the list shown is captured before the IO call (a busy IO lane could delete the bookmark of a history row) | | none |
| K20-K22 | Downloads "Clear finished" text, Home hint "Search or type a URL", confirm buttons "Forget"/"Reset" | words only | | none |

## Left out, and why (from the merged report; still open for the owner or a later session)
- Sync failure still saves offsets (`Engine.checkpoint`): a correct fix needs a small design (terminal states must still be saved).
- `NetworkMonitor.onLost` forcing offline: callback order on Android 10 unconfirmed.
- Phone rows holding wake/Wi-Fi locks, "Pause all" skipping phone rows: looks deliberate, owner's call.
- "Add bookmark" removes an existing bookmark (toggle behind a fixed label), "Close all tabs" without a question, suggestions only when Google is the engine: owner's calls.
- Tab-grid previews not capped, UI-thread timings, `prefsChanged` called twice, Settings regrouping, "Pin to Home" in the page menu: need tablet numbers or are larger design changes.
- WebView-only items: that build is not shipped.
- Two reviewer claims were wrong: autofill exclusion constant (it is the excluding one), LiveDiag sending after leaving (documented: a queued send may finish).
