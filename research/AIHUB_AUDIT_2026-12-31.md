---- MERGED REPORT ----

I'll read the bundle from the start, 300 lines at a time.

# Ledgers

C-numbered claims carry their own line in section 9. These ledgers list only what each report holds besides its CLAIM lines.

## Ledger: REPORT 1, Gemini high
Nothing besides its 3 claims (C39, C126, C127).

## Ledger: REPORT 2, DeepSeek cheap and good
- R2-01 MuxJournal.recover reads the whole journal into memory (side remark tied to C131) | core/media/MuxJournal.kt

## Ledger: REPORT 3, Qwen4-Max
- R3-01 Update prefs and file stat load on the main thread at cold start | update/UpdateManager.kt:202
- R3-02 Doubt: may a normal app uid run `cmd package compile` on Android 10 | update/SpeedUp.kt:78
- R3-03 Doubt: duplicate word pairs are not merged in the lexicon tool | tools/GlideLexiconCompiler.kt:51
- R3-04 Doubt: exitIfIdle does not re-post when a download still needs the service | ProcessLife.kt:52
- R3-05 Diagnostics report is built on the UI thread | diag/Health.kt:180
- R3-06 Site shield overrides may load after the first page's requests | shield/Shields.kt:23
- R3-07 Doubt: does GeckoWebExecutor refuse local-network targets | download/DownloadController.kt:314
- R3-08 Wish plan: `copyAddress` listener method, 44 dp icon, log characters only | ui/VideoPanel.kt, web/VideoFlow.kt

## Ledger: REPORT 4, Claude Sonnet 5.5 (Google)
Failed, no report.

## Ledger: REPORT 5, GLM5.3 Max
- R5-01 WebView build: progress may stay after a download-only navigation | webview BrowserWebViewClient.kt:104
- R5-02 Doubt: does the engine expose `responseStatus` for the challenge guard | codec-main.js:22
- R5-03 Doubt: how often the idle-stop race happens | download/DownloadService.kt:65
- R5-04 Doubt: does Gecko report the backslash address verbatim | core/url/UrlParts.kt:123
- R5-05 Date/time keypad is reachable only if the caller passes it | core/input/editor/FieldInfo.kt:16

## Ledger: REPORT 6, Beam free
- R6-01 Side remark "blocked-scheme bypass", no detail given | core/url/Omnibox.kt
- R6-02 Side remark "instance-level lock", no detail given | courier/CourierPrefs.kt
- R6-03 Announces a "robustness suggestion below" that is not in the report | GeckoPrefs.kt

## Ledger: REPORT 7, Iceman free
- R7-01 hard_restart uses shell=True and leaves a log handle open | tools/emu/soak.py:951
- R7-02 DASH rows have no file link per resolution, only the manifest | web/VideoFlow.kt:937
- R7-03 SpeedProfile check was not run against the release APK | tools/verify-apk.sh:76

## Ledger: REPORT 8, Hy4.1 flash
- R8-01 Finder keeps the final address and stores the first one as alias; copy must use `url` | web/ShieldsBridge.kt:240
- R8-02 Doubt: `touched` persists when a second rotation extends a turn | core/media/TurnSettleMachine.kt:108
- R8-03 The wish cannot be built in Tab.kt, only in the Gecko list | web/Tab.kt:87

## Ledger: REPORT 9, GLM 5.4 max
- R9-01 Referer may be cut to the origin by the engine's default policy | net/GeckoFetcher.kt:31
- R9-02 getevent key names could break the glide lab's scaling | tools/emu/glide_emu.py:48
- R9-03 HLS with separate sound: the copied quality playlist has no sound | web/VideoFlow.kt:897
- R9-04 Single-file DASH representation has a real direct file link; copy that | web/VideoFlow.kt:937, core/media/Dash.kt:178
- R9-05 Stale comment: "come back paused" | geckoapp BrowserActivity.kt:590
- R9-06 Two network callbacks exist, no change proposed | net/NetworkMonitor.kt, download/DownloadController.kt

## Ledger: REPORT 10, Muse
- R10-01 Wish plan: `copyUrl` in Choice, carried through the rename copy, https/http only | ui/VideoPanel.kt:34
- R10-02 Mark the clipboard entry sensitive on SDK 33+ | geckoapp BrowserActivity.kt:5470
- R10-03 Phone fetch guard checks an address, then resolves the name again | core/download/UrlConnectionFetcher.kt:27
- R10-04 Phone hand-over enqueues outside the lock, cancel can be missed | core/courier/PhoneBackend.kt
- R10-05 BackScroll keys are full URLs with no length cap | core/session/BackScroll.kt:17
- R10-06 savedSeq and MiniTracker ids are never pruned | core/download/Engine.kt:877, MiniTracker.kt:14
- R10-07 Checkpoint counters reset before the sync succeeds | core/download/Engine.kt:887
- R10-08 Remembered-unticked bookmark hosts are not used as clear evidence | core/clear/ClearDataFlow.kt:100
- R10-09 Doubt: top-level data:/javascript:/resource: allowed at the delegate | web/TabDelegates.kt:153
- R10-10 Doubt: DASH XML external entities | core/media/Dash.kt:77
- R10-11 Doubt: long press may cover text selection | geckoapp delegates
- R10-12 BenchServer has no thread bound, loopback only | optimizer/BenchServer.kt
- R10-13 Doubt: boot start of a specialUse service on Android 16 | courier/BootReceiver.kt
- R10-14 Tab count is unbounded in the WebView build | webview BrowserActivity.kt
- R10-15 enqueueStream returns silently when streams is null | download/DownloadController.kt:272
- R10-16 Stream info shared across tabs may carry the first tab's name | web/VideoFlow.kt
- R10-17 About 406 empty catch blocks, style only | whole tree

## Ledger: REPORT 11, SubQ Savant 1.5
Failed, no report.

## Ledger: REPORT 12, Muse Ember 1.1
- R12-01 File probe decodes three pictures at natural size in parallel | kestrel-shields/pagetime.js:90
- R12-02 Trailing empty scriptlet arguments are stripped | core/filter/ScriptletRules.kt:198
- R12-03 Duplicate regex flags pass the Kotlin check | core/filter/ProceduralRules.kt:103
- R12-04 Trailing-dot host misses site cosmetic rules | core/filter/FilterSet.kt:439
- R12-05 `important` on query rules is accepted and never used | core/filter/QueryRules.kt:327
- R12-06 Does any real list badfilter a site-flag rule | core/filter/FilterSetBuilder.kt:213
- R12-07 Duplicate word pairs in the lexicon tool, as R3-03 | tools/GlideLexiconCompiler.kt:51
- R12-08 Newline injection into the lab log | tools/sitelab/adlab.py:61
- R12-09 Query values spliced raw into lab pages | tools/sitelab/soaklab.py:460
- R12-10 Lab opens 10.0.2.3 where others use 10.0.2.2 | tools/sitelab/vidlab_srv.py:135
- R12-11 loadSites catches only profile() failures | core/clear/ClearDataFlow.kt:50
- R12-12 remember() turns off sites the planner never ticked | core/clear/KeepSites.kt:174
- R12-13 A stopped ConnectProxy cannot be started again | core/courier/ConnectProxy.kt:85
- R12-14 hello alphabet doubt, settled by the reviewer: URL-safe | core/courier/CourierHost.kt:141
- R12-15 Do loaded snapshots share mutable parts | core/courier/JsonRecStore.kt:67
- R12-16 Is the same-id save race reachable | core/courier/JsonStreamStore.kt:33
- R12-17 meteredOk and expiresAt are also dropped on a phone restart | core/courier/PhoneBackend.kt:453
- R12-18 IPv6 phone host would parse empty, settled: IPv4 gateway only | core/courier/ProxyLink.kt:82
- R12-19 Do both builds show the video sheet | app/src/webview

## Ledger: REPORT 13, GLM 5.3 Flash
- R13-01 Cost of the careful glide pass is unmeasured | core/input/glide/GlideDecoder.kt:312

## Ledger: REPORT 14, MiMo V2.6 Pro
Nothing besides its 12 claims.

## Ledger: REPORT 15, GPT 6.2 Sol Max
- R15-01 Media preload suppression misses later attribute changes | app assets/js/shields.js:189
- R15-02 recentMean("tab") takes the first of two page processes | diag/CpuMeter.kt:162

## Ledger: REPORT 16, DeepSeek V4 Flash
Failed, no report.

# Checks

The tablet match is running the released browser (alpha177), and I'm checking on a public test page whether a date field can be used at all. The blueprint comes right after this.

# BLUEPRINT

## 1. Summary

**What the round found.** The app is sound at its core, but the check confirmed real faults in five places:
- the download engines: removed rows come back, "finished" turns into "paused", and record files are written by two threads at once
- the process life rules: the app can end while it is in use
- clearing browsing data
- addresses that carry a name and password
- a few page scripts

The owner's wish can be built in full with a small, separate change to the Save video sheet.

**Counts.**

| | Claims (C1 to C208) | Extra ledger items |
|---|---|---|
| Read | 208 | 75 |
| Kept | 76, in 41 fix items | 12, inside those items |
| Merged into another claim | 11 | 0 |
| Left out | 121 | 63 |

Reports 4, 11 and 16 failed and hold nothing.

**Order of work.**
1. F2, then F5, then F3 and F4 (saved files and the download engines).
2. F38, the owner's wish.
3. F1 and F6 to F33.
4. F34 to F37.
5. F39 to F41.
6. Because extension files change (F27, F28, F35), bump the Kestrel G versionCode and run `bash tools/sync-ext-version.sh` before the release.

**What was tested here.** Nothing was changed and nothing was built. `vps emu start goarm --online` (tablet match) ran the released alpha177, which lacks the two newest commits:
- On a public HLS demo page the Save video sheet listed 1080p, 720p, 480p, 288p and 184p. No row had a copy control, and that is the starting point for F38.
- `vps emu crashes` listed no crash.
- The date field (F30) was **not** settled: three taps on a form page opened no dialog, but the page picture could not be read here, so it is not known which fields were hit.
- The backslash address (F16), the timing faults and every kept change are confirmed by reading the code only.

**Shortened.** Reasons are one line each, and reviewers' wording is not repeated. Section 9 carries the reasons for the claims, and section 6 covers the extra ledger items.

## 2. The owner's wishes

**W1. "A copy symbol next to each resolution video source" that copies "the exact and complete link to the corresponding video".**
Status: **BUILT BY F38** (the whole wish). Not tested against the real thing until the build runs on real sites. Three limits come from the sites, not from the app:
- **HLS streams:** a quality has no single file. Its direct link is that quality's own playlist address (.m3u8), and that is what is copied.
- **DASH streams cut into parts:** no address per quality exists, so each row copies the stream's manifest (.mpd). When a quality is one file, its file address is copied.
- **Locked links:** some servers refuse a link opened outside their own page, or let it expire.

## 3. Hardware and operating system

HARDWARE AND OPERATING SYSTEM (read this first)
This app runs on one specific device. ALL code must be optimized for exactly this hardware and operating system. Judge every finding and every fix against it, and never propose anything that will not run well on it. These facts were measured on the tablet itself; if you have the `vps` command, `vps tablet` prints the full spec (codecs, sensors, WebView, settings screens, measured timings).
- Device: Alps 711 tablet (Build.MODEL "711", Build.DEVICE tb8168p1_bsp). Not rooted, bootloader locked, one user only.
- Processor: MediaTek MT8168B, four small Cortex-A53 cores at 850 to 2001 MHz on one shared clock (one busy thread speeds up and drains all four; there are no big cores). 32-bit only: native code must include armeabi-v7a, arm64-v8a cannot load. Keep heavy work to 2 or 3 threads.
- Graphics: Mali-G52 with ONE core (the driver's name says "MC2"; ignore it). OpenGL ES 3.2, ASTC textures. Do not use Vulkan. Keep overdraw low; no full-screen blur, large shadows or stacked transparency.
- Memory: 2 GB RAM (1.91 GiB visible, about 1 GB available), low-RAM Android Go device. Java heap limit 128 MB; do not use largeHeap. Background apps are killed early: save state early, free caches in onTrimMemory().
- Storage: 32 GB eMMC, about 90% full, slow when writing. Bound every cache and database, batch writes, no disk work on the main thread.
- Operating system: Android 10 Go edition, API level 29 exactly, security patch July 5, 2021, kernel 4.14.141. Guard anything newer (no dynamic colour, RenderEffect, platform splash screen, predictive back, runtime notification permission).
- Screen: 600x1024 px at 170 dpi, 7.2 inch, used upright: 564x891 dp between the bars (600x947 px), three-button navigation bar. sw600dp resources never apply; decide layouts from the window width. Font scale 1.2: text must fit at 1.2 and survive 1.3. mdpi or vector images.
- Refresh rate: 65.3 Hz, so a frame has 15.3 ms, not 16.7. Never hard-code 60 Hz. Animator scales are sometimes 0: never make logic wait for an animation.
- Not available: drawing over other apps, notification listeners, picture-in-picture, split screen, pinned shortcuts, Google Play services (no FCM, Play Billing, Play Integrity, GMS location or downloadable fonts), NFC, cellular, app widgets (not declared). Nothing may depend on them.
- Sensors: only the accelerometer sends data. Gyroscope, compass, light, proximity and every fused sensor are listed but were silent in a test, and hasSystemFeature() wrongly claims them and a front camera. Check that real events arrive before showing such a feature.
- Camera: one rear 2 MP camera, fixed focus, no flash, sensor orientation 270 degrees. Location is GPS only.
- WebView: Chromium 74 (2019) and it will not be updated. `?.` and `??` are syntax errors that stop the whole script; no flexbox gap, aspect-ratio, clamp(), :has() or prefers-color-scheme. Build web code for chrome74; prefer native screens.
- Video: H.264, HEVC and VP9 in hardware, 8-bit only, best at 480p to 720p (1080p30 at most). No AV1, 10-bit, HDR, Dolby or DTS. One video at a time.
- The owner's setup: his launcher (com.tj.launcher) and LinkMeter always run as accessibility services, so every screen update costs extra CPU: no per-second or per-frame text changes over large areas. His keyboard is Swoop (app.swoop.keyboard). Battery saver goes on and off often; the VPN drops when the screen goes off.
- Targets: installed size under 40 MB, memory (PSS) 90 MB or less (games 150), cold start far under 5 s, frames under 15.3 ms (a tuned app here already has a median of 11 ms). R8 and a baseline profile in the release build. No polling, wake locks or services off screen unless the owner asked for them.
- Not known, so do not guess: the true battery capacity (read the percentage only), the real top graphics clock, whether FM radio works, and whether the silent sensors ever work.

## 4. The fix list

Paths are shortened. `gecko/` is `geckoapp/src/main/kotlin/app/kestrel/browser/`, `app/` is `app/src/main/kotlin/app/kestrel/browser/`, `webview/` is `app/src/webview/kotlin/app/kestrel/browser/`, `core/` is `core/src/main/kotlin/app/kestrel/core/`, and `shields/` is `geckoapp/src/main/assets/kestrel-shields/`. "Cost: none" means no measurable size, speed or memory cost. Every item ends with a run of `:core:test :app:testDebugUnitTest`. `OwnerRulesTest` pins some source lines, so change a pinned line only together with its test.

### A. Bugs, crashes, security and data problems

**F1. The app can end itself while it is in use**
- From: C1 (R3, R15), R15-05. Checked: `app/ProcessLife.kt:44-58`, `app/shield/UpdateJob.kt:21`, `gecko/optimizer/OptimizerActivity.kt:87`, `gecko/BrowserActivity.kt:573, 1137, 3891`.
- Now: `exitIfIdle` only trusts `uiAlive`. The WebView build never sets it, so the daily list job ends a visible browser after 3 s. In Kestrel G, leaving the Auto-tune screen sets it to false although the browser screen still exists below.
- Change: add `@Volatile var browserScreens = 0` to `ProcessLife` and make the first line of `exitIfIdle` `if (uiAlive || browserScreens > 0) return`. Count up next to `gecko/BrowserActivity.kt:573` and in `webview/BrowserActivity.onCreate`. Count down in both `onDestroy` methods, only when that screen was counted. In `OptimizerActivity.onStop` use `ProcessLife.uiAlive = ProcessLife.browserScreens > 0`.
- Safe: main thread only. With no browser screen left, the exit works as before. Cost: none.
- Test: a unit test where one screen is counted and `maybeExit` does not end the process, and with zero screens it does. On goarm: open and leave Auto-tune, wait 5 s, the same process is still there.
- SIZE: hard

**F2. A failed file replacement deletes the good file**
- From: C25 (R15), C142 (R3). Checked: `app/Io.kt:68-72`, `app/shield/FilterUpdater.kt:218, 279, 356`.
- Now: when the rename fails, `Files.move(REPLACE_EXISTING)` removes the target first on API 29, and FilterUpdater deletes the target itself. A second failure loses the session file or the filter set.
- Change: in `replaceFile` use `StandardCopyOption.ATOMIC_MOVE` instead of `REPLACE_EXISTING`. Use `Io.replaceFile(tmp, dest)` at the three FilterUpdater places. At 218, a `false` counts as a failure of that list and its ETag is not stored. At 279, a `false` returns `Result.Failed("Not enough room to save the lists; kept the current ones")` before the markers are deleted.
- Safe: the first rename is unchanged and does the work in the normal case. Cost: none.
- Test: extend `Aud10Test.kt:50` with a target that cannot be replaced (a non-empty folder) and check that it survives.
- SIZE: hard

**F3. File downloads: removed rows return, finished rows turn into paused, crash counting and restart are lost**
- From: C21, C23, C112, C113, C114 (R14). Checked: `core/download/Engine.kt:107, 166-186, 311-325, 338-369, 818-864, 887-929`.
- Now: `checkpoint` and `persist` write a row even after `remove`. A pause during VERIFYING leaves `stopState` set, so a COMPLETED download becomes paused. A paused or failed job keeps its file open. The crash count of a resumed download never reaches the disk. `requeue(wipe = true)` forgets the wipe while a worker is still stopping.
- Change:
  1. In `persist` and `checkpoint`, take the snapshot only when `jobs[rec.id] === job` (under `lock`), otherwise return.
  2. In `tryFinishStop`, when the job is no longer in `jobs`: close the sink, delete the leftover only for CANCELED, and return.
  3. In the COMPLETED block (919-924), unless `job.stopState == CANCELED`: set `stopState = null`, `stop = false`, `restartAfterStop = false`.
  4. At the end of `tryFinishStop`, for every state except CANCELED: `try { job.sink?.close() } catch (e: Exception) {}` and `job.sink = null`. `start` reopens it, and `readable()` falls back to `sinksReadable`.
  5. In `start`, when `rec.crashes > 0` and the file is partial, call `persist(job)` right after the state becomes STARTING.
  6. Add `wipeAfterStop` to `Job` as StreamEngine has it (587). `requeue` sets it, and `tryFinishStop` runs `wipePartial` before going back to QUEUED.
- Safe: the order "sync, then save" stays. Step 4 runs only when `alive == 0`. Cost: none, and fewer open files.
- Test: one JVM test per step with the existing fake fetcher and store.
- SIZE: hard

**F4. A download resumed before its first byte can be cut short**
- From: C22 (R14). Checked: `core/download/Engine.kt:348-369, 520-534, 670-678, 694`.
- Now: the probe stores the old size before any byte is written. When the server later answers 200 with another length, `fullReply` keeps the old end: a longer file is cut and marked complete, a shorter one fails.
- Change: in `start`, when `reached == 0L`, run `wipePartial(job)` and `spawnWorker(job, null)`, which probes again. In `fullReply`'s `onlySeg` branch, set `seg.end` and `rec.total` from the reply's Content-Length when it is known and differs, and take the new etag and last-modified.
- Safe: only downloads with nothing written are affected. Cost: one more small request in that case.
- Test: probe says 100 bytes, pause, resume with a 200 of 150 and of 50 bytes. Both files must be complete.
- SIZE: hard

**F5. Two threads write the same video record file**
- From: C20 (R12), R12-16. Checked: `core/media/StreamEngine.kt:510, 526, 559-566, 796, 1420`, `core/courier/JsonStreamStore.kt:33-47`, `app/download/StreamStoreFiles.kt:43-75`.
- Now: the snapshot is taken under a lock but saved outside it, from the control and worker threads. Both use one `<id>.json.tmp`, so a torn or older record can win.
- Change: add `private val saveLock = Any()` to StreamEngine. `persist` runs snapshot and `store.save` inside `synchronized(saveLock)`. Every `dropJob` plus `store.delete` pair runs inside the same lock.
- Safe: lock order is always `saveLock`, then `lock`. Never call `persist` while holding `lock` (check every caller in the Grep list of `persist(`). Cost: saves of different videos wait for each other for one small write.
- Test: 4 threads persist one record 500 times. The file always parses, and the last state wins.
- SIZE: hard

**F6. A system pause lets queued videos start (tablet and phone helper)**
- From: C47 (R2). Checked: `core/media/StreamEngine.kt:513, 568-578`, `core/download/Engine.kt:204`, `courier/.../CourierRuntime.kt:163-191`.
- Now: `pauseAllSystem` stops active jobs only. Each stop then calls `startQueued`, so a queued one starts, even in a phone helper run that is being closed.
- Change: in both engines, first turn QUEUED rows and WAITING_NETWORK rows that are not running into PAUSED_SYSTEM (as `pauseOne` does at 508-510), persist them, then stop the active ones.
- Safe: PAUSED_SYSTEM rows come back through the existing resume of interrupted downloads. Check that it covers both engines. Cost: none.
- Test: `maxActive = 1` with two jobs, `pauseAllSystem`. Nothing runs, both read PAUSED_SYSTEM, and both resume.
- SIZE: hard

**F7. Stopping the download service can collide with a new download**
- From: C57 (R5). Checked: `app/download/DownloadService.kt:59-92`.
- Now: the idle tick calls plain `stopSelf()`. A start that is already on its way is then cut off, and Android can end the app for a missing `startForeground`.
- Change: remember `startId` in `onStartCommand` as `lastStartId`. In the tick: `if (idleTicks >= 3) { if (stopSelfResult(lastStartId)) { stopForeground(STOP_FOREGROUND_REMOVE); ProcessLife.maybeExit(); return } else idleTicks = 0 }`.
- Safe: a refused stop only means another round of ticks. Cost: none.
- Test: Robolectric: with a newer start id the service stays, with the current one it stops.
- SIZE: hard

**F8. "Pause all" and "Resume all" skip downloads that run on the phone**
- From: C58 (R5). Checked: `app/download/DownloadController.kt:440-443`, `core/courier/PhoneBackend.kt:176-177, 224-228`.
- Change: add `pauseAll()` and `resumeAll()` to PhoneBackend: collect the ids of rows with `phase == PHONE` and a `remoteId` under the lock, then call `remoteOp(id, "pause")` or `"resume"` for each. Call them from the controller's `pauseAll` and `resumeAll`.
- Safe: the same calls as the single row buttons, on the backend thread. An unreachable phone is noted as before. Cost: one small request per row.
- Test: extend `PhoneBackendTest`: two phone rows, both get the action.
- SIZE: hard

**F9. One slow server can block every video look-up**
- From: C53 (R3). Checked: `app/download/DownloadController.kt:300-303, 329, 359-364`.
- Now: one thread does all look-ups. A server that sends a byte now and then never hits the read timeout. When a server ignores Range, everything before the wanted part is read.
- Change: take `val until = SystemClock.elapsedRealtime() + 25_000` before each read loop and leave the loop when it is over (text: result null, bytes: keep what arrived). In `fetchBytes`, stop at once when the status is 200 and `from > 1 MB`.
- Safe: callers already handle null. Cost: none, and less data.
- Test: a fake body that returns one byte per call ends in time. A 200 with `from` = 50 MB reads nothing.
- SIZE: hard

**F10. A video handed to the phone loses its login headers after a restart**
- From: C110 (R12), R12-17. Checked: `core/courier/PhoneBackend.kt:453-463`, `core/media/StreamEngine.kt:57-69`.
- Now: `streamJson` and `streamOf` drop `masterUrl`, `frame`, `headerSets`, `madeAt` and `expiresAt`, so a fall-back to the tablet cannot renew the address.
- Change: write and read these five fields with the same names. A missing field reads as null, 0 or an empty list. Read at most 8 header sets.
- Safe: old files still load. Cost: some hundred bytes per row.
- Test: write, load, compare. Load a file without the new fields.
- SIZE: hard

**F11. A resumed video download changes its shown name**
- From: C207 (R14). Checked: `core/media/StreamEngine.kt:782-792`.
- Now: `applyName` runs at every start, so a name that storage changed (for example "film (1).mp4") goes back to the wrong one.
- Change: run `applyName(job, media)` only when `rec.destUri == null`, or right before `sinks.create` when the old output could not be opened again.
- Safe: the first run is unchanged. Before moving the call, check that nothing else it sets (extension, mime) is needed on a resume. Cost: none.
- Test: the sink renames to "x (1).mp4", pause, resume. The name stays.
- SIZE: hard

**F12. Tabs and bookmarks with very long addresses disappear**
- From: C12 (R10, R12), C27 (R15), C157 (R10). Checked: `core/session/SessionCodec.kt:41-80`, `core/backup/BackupCodec.kt:46, 113, 145-146`.
- Now: the writer accepts any length, but the reader drops tabs over 4,096 characters and backup entries over 2,048. Tab 101 and later are cut by position, even when one of them is the open tab.
- Change: one constant of 16,384 characters for session tabs and for backup bookmarks, tabs and history. Leave the limit for Home pins. The writers skip anything longer, so writer and reader agree. In `SessionCodec.encode`, when there are more than 100 tabs, keep the selected one and the 99 most recently active, in their order. Clip titles to 200 when writing.
- Safe: old files stay readable. The 12 MB backup cap stays. Cost: at most 1.6 MB for a session of 100 extreme tabs, normally nothing.
- Test: round trips with 5,000 and 20,000 characters, and with 120 tabs.
- SIZE: hard

**F13. "Clear history" is undone by the next save**
- From: C8 (R8), C30 (R15). Checked: `gecko/BrowserActivity.kt:3967-3973, 4021-4054`.
- Now: the wipe forgets `stateWritten` but not `state`, so the next save writes every tab's Back list again. Wipe and save also run on two different threads.
- Change: in `wipeHistoryLocal`, for every tab: remove `saveRunnable`, call `session?.purgeHistory()`, set `g.state = null`. A tab without a live session gets `pendingLoad = url` when it has none. Run `TabStateStore.wipe` in `Io.fast` (the save's own thread). Keep the other wipes in `Io.exec`, then call `scheduleSave()`.
- Safe: the open pages stay. Their Back lists are empty afterwards, which is what clearing history means. Cost: none.
- Test: goarm: open 3 pages in a tab, clear history, press Home, restart. Back is empty, the page is there, and `files/tabstate` holds no old address.
- SIZE: hard

**F14. "Clear data, keep these sites" reports too early and can clear a kept site**
- From: C10, C11, C73 (R10). Checked: `core/clear/ClearDataFlow.kt:71-114`, `core/clear/KeepSites.kt:149-154`.
- Now: a fixed 20 s timer says "Cleared" while calls are still running. Kept sites beyond the 40 shown are not in the request and get cleared. Unread cookies are not reported when a storage folder was found.
- Change: replace the fixed timer with one that starts again at every answered `step()` and when the site scan ends (a counter, only the newest timer may finish; 60 s for the scan, 20 s after that). When it does fire with calls pending, log the number. In `suggest`, skip a row only when the list is full **and** the site is not in `kept`. At line 107 use `found.profiles == 0 || !found.cookiesRead`.
- Safe: the words on the screen stay the same. The list is only longer when more than 40 sites are kept. Check in `ProfileSites.kt:28-38` that a profile without a cookie file counts as read. Cost: none.
- Test: a clearer that answers after 25 s, 45 kept sites, a scan with unread cookies.
- SIZE: hard

**F15. "Forget what the keyboard learned" keeps the file**
- From: C24 (R14). Checked: `gecko/BrowserActivity.kt:3914-3918`, `app/ui/MiniNav.kt:305, 405-409`.
- Now: Swoop always opens, so `glide` is always null, `forgetAll` never runs and `glide_personal.txt` stays.
- Change: call `miniNav.forgetLearned()` when it is initialised, and delete the file in `Io.exec` in **both** cases.
- Safe: the frozen keyboard engine is not touched. Cost: none.
- Test: write the file, call `forgetGlide`, the file is gone.
- SIZE: simple

**F16. Names and passwords inside addresses are saved or shown**
- From: C6 (R5), C28, C29, C32, C38 (R15), R5-04. Checked: `core/url/UrlParts.kt:58-64, 123-130`, `gecko/BrowserActivity.kt:3840`, `webview/BrowserActivity.kt:732`, `app/data/BrowserDb.kt:149-151`, `app/diag/Health.kt:35`, `app/diag/PageTimes.kt:29-35`.
- Now: `withoutUserinfo` does not stop at a backslash, although `parse` and the engine do, so `https://victim.com\@attacker.com/x` is stored as attacker.com. The tab backup, the history import and two diagnostic lines do not strip at all.
- Change: in `withoutUserinfo`, end the authority at `\` too when the lower-cased scheme is http, https, ws, wss, ftp or file. Use it in both `tabsForBackup`, in `importHistory` (insert and update) and in `Health.where` before the query is cut. `PageTimes.hostOf` becomes `UrlParts.hostOf(url) ?: ""`.
- Safe: addresses without a name part stay the same. Cost: none.
- Test: unit tests for the backslash case, a normal name and password, and an IPv6 host.
- SIZE: hard

**F17. Diagnostics can keep a path of a visited site**
- From: C17 (R10), C43, C44 (R2). Checked: `core/livediag/DiagScrub.kt:33-34`, `PrivateScrub.kt:16-17`.
- Now: `host.example:8080/path` keeps `:8080/path`. Real sites such as `app.slack.com/x`, `java.com` or `android.com` pass as code names.
- Change: add `(?::\d{1,5})?` after the host group in HOSTISH, as PrivateScrub has it. A name counts as code only when the prefix matches, no path follows, **and** it has an upper-case letter or starts with `app.kestrel.`, `org.mozilla.geckoview`, `com.android` or `com.google.android`. Use one shared function in both files.
- Safe: class names in stack lines have an upper-case letter. Cost: none.
- Test: the four names above, a real stack line, and `host:port/path`.
- SIZE: hard

**F18. Live diagnostics trust an old privacy check**
- From: C34, C35 (R15). Checked: `app/diag/LiveDiag.kt:236-245, 269, 292, 306-307`.
- Now: "the repository is private" is trusted for 24 hours. `sendFile` does not look at the switch and the private tabs again after its network check.
- Change: ask `repoState(token)` before every upload (remove the 24 h condition). In `sendFile`, repeat line 269 right before the first `put`, and in all three senders before each repeated `put`.
- Safe: at most 4 uploads a day. Cost: up to 4 small requests a day.
- Test: a fake that turns PUBLIC between two uploads. Nothing is sent.
- SIZE: hard

**F19. The Shields extension can stay off without a trace**
- From: C15 (R10). Checked: `gecko/web/ShieldsBridge.kt:511-527`, `gecko/web/SiteFixes.kt:65`.
- Now: a failed install only writes to logcat, and an extension the engine switched off is never switched on.
- Change: on failure call `Health.log("shields", "ext-failed", e.javaClass.simpleName)` and try again after 3 s and 15 s while `current === bridge`. On success, when `!ext.metaData.enabled`, call `controller.enable(ext, EnableSource.APP)` as SiteFixes does.
- Safe: nothing changes when the install works. Two tries at most. Cost: none.
- Test: goarm: a normal start logs `ext-version` once and no `ext-failed`.
- SIZE: hard

**F20. Two small stores can lose an update**
- From: C3 (R3, R15), C26 (R15). Checked: `app/data/DataMeter.kt:18-30`, `app/data/Accounts.kt:14-21`.
- Now: UI and worker threads read and write the same values without a lock. An account list just saved can be replaced by an older copy in memory.
- Change: add `@Synchronized` to `DataMeter.totalBytes` and `reset`, and to `Accounts.get`, `set` and `reload`.
- Safe: no other lock is taken inside. Cost: none.
- Test: the existing tests, plus a two-thread test for `Accounts`.
- SIZE: simple

**F21. The Save video sheet can list a quality twice, or lose it for another tab**
- From: C40 (R2, R5, R10), C41 (R2), C132 (R3). Checked: `gecko/web/VideoFlow.kt:50-51, 109, 389, 408, 418, 644, 735-738`, `core/media/MediaList.kt:71-72, 374-383`.
- Now: the "belongs to a master list" mark exists twice: per tab in `MediaCandidate.child` and in one global set that another tab can empty. The film picker ignores it.
- Change: use `c.child` at 408, 418 and 644, and add `!it.child` to the filter in `pageFilm` (389). Remove `children` and `childUrls`. `noteChildren` must still run in both places where a master is read (172 and 737).
- Safe: `child` is already filled by both paths. Cost: less memory.
- Test: a master read early gives one row per quality. The same page in two tabs keeps its rows after one tab leaves.
- SIZE: hard

**F22. A pressed stream address is taken for a video file**
- From: C128 (R2). Checked: `gecko/web/VideoFlow.kt:308`.
- Change: use `MediaSniff.classify(direct, null) ?: MediaKind.FILE` instead of the fixed `MediaKind.FILE`.
- Safe: ordinary files classify as before. Cost: none.
- Test: `.m3u8` gives HLS, `.mpd` gives DASH, `.mp4` and an address without an ending give FILE.
- SIZE: simple

**F23. A damaged sound frame stops the MP4 writer**
- From: C116 (R14). Checked: `core/media/AudioFrames.kt:127`.
- Now: a two-bit field from the stream picks an entry of a table with three.
- Change: return -1 (no frame) when the index is 3.
- Safe: 3 is a reserved value, no valid file has it. Cost: none.
- Test: a header with the value 3 gives no frame and no exception.
- SIZE: simple

**F24. The file check line shows raw types and "0 KB"**
- From: C18, C172 (R12). Checked: `core/prompt/FilePickFacts.kt:12, 19, 64-67`.
- Change: use `typeWord(p.type)` in all three branches, and "unknown size" when `bytes < 0` at line 66, the word the other two branches use.
- Safe: `image/png` reads as before. Cost: none.
- Test: extend `FilePickFactsTest` with a type that carries a path and with size -1.
- SIZE: simple

**F25. Search suggestions lose matches**
- From: C121 (R15). Checked: `app/data/BrowserDb.kt:102-110`.
- Now: history only fills the slots left by bookmarks, then doubles are removed, so slots stay empty.
- Change: ask history with the full `limit` and return `out.distinctBy { it.url }.take(limit)`.
- Safe: the same query with a few more rows. Cost: none.
- Test: a bookmark that is also the top history entry. The list is still full.
- SIZE: simple

**F26. The "restarting Kestrel" notification stays**
- From: C154 (R9). Checked: `gecko/optimizer/ProcessRestart.kt:16-38`, `gecko/BrowserActivity.kt:3755-3765`.
- Now: only Auto-tune removes it. After the owner's own restart it stays, and a tap on it starts the browser anew.
- Change: call `ProcessRestart.clearFallback(applicationContext)` inside `Io.exec` in `gecko/BrowserActivity.onCreate`, after the screen is built, when `GeckoPrefs.autoTuneActive` is false.
- Safe: a running Auto-tune keeps its own. Cost: none.
- Test: goarm: restart from Settings. The notification is gone when the browser is back.
- SIZE: simple

**F27. The video gate forgets attribute changes**
- From: C83, C84, C86 (R12). Checked: `shields/gate-main.js:149-165, 430, 467-491, 527-543`.
- Now: a normal address set with `setAttribute` leaves the held stream address behind, and the old one wins at the press. Removing `autoplay` is ignored. Removing `preload` lets the page load bytes before a press.
- Change: in the `setAttribute` wrapper, when `n === 'src'`, the value is no blob and `r.hasSrc`: set `r.hasSrc = false; r.src = null`. In the `removeAttribute` wrapper, while `on && r && !r.open`: for `autoplay` clear `r.hasAutoplay` and `r.autoplay`; for `preload` set `r.hasPreload = false; r.forced = true`, keep the real attribute at `none` and return.
- Safe: opened videos are untouched. `openEl` already restores a `forced` element. ES5 only. Cost: none.
- Test: three cases in the gate tests of `web-tests`.
- SIZE: simple

**F28. The pop-up guard: a dead player area and a script stop**
- From: C175, C176 (R12). Checked: `shields/guard-main.js:109-118, 324-348, 365-369`.
- Now: each sweep starts up to two more timer chains that share 15 rounds. They run out early, and a frame that appears later stays untouchable. The stand-in for a refused window has no `addEventListener`, so the page's script stops there.
- Change: keep one `giveTimer` and clear it before setting it. Count a round only when the timer fired. Remove the second `giveBack()` (369). Give `standIn()` the empty functions `addEventListener`, `removeEventListener`, `moveTo`, `moveBy`, `resizeTo`, `resizeBy`, `scrollTo`, and a `dispatchEvent` that returns true.
- Safe: nothing more opens. Cost: fewer timers.
- Test: a frame that fades in after 20 s takes touches again. A refused window accepts `addEventListener`.
- SIZE: simple

**F29. Cancelled site exceptions in the filter lists still count**
- From: C89 (R12), R12-06. Checked: `core/filter/FilterSetBuilder.kt:114-121, 213-214, 216, 231`.
- Now: hosts, patterns and address rules honour `$badfilter`. The site flags do not.
- Change: collect site rules as (host hash, flags, `r.key`) in three growing arrays, like `addHost`. In `build`, fill `siteMap` from the entries whose key is not in `badKeys`.
- Safe: lists without such a line give the same result. The file format stays. Cost: 20 bytes per site rule while compiling.
- Test: `@@||a.example^$elemhide` together with its `badfilter` twin, in both orders.
- SIZE: simple

**F30. Date and time fields of web pages cannot be used**
- From: C64 (R10). Checked: `gecko/web/TabDelegates.kt:308-365`, no other prompt code in `gecko/`.
- Now: no `onDateTimePrompt`, so the engine drops the question and nothing happens on a tap.
- Change: add `onDateTimePrompt` for DATE, TIME, DATETIME_LOCAL and MONTH, and return null for WEEK as today. Show Android's own `DatePickerDialog` and `TimePickerDialog` (24 h by the system setting, DATETIME_LOCAL one after the other, MONTH by the date dialog with the day ignored). Start at `defaultValue` when it can be read, else now, and set min and max from the prompt. Answer once with `confirm("yyyy-MM-dd")`, `"HH:mm"`, `"yyyy-MM-dd'T'HH:mm"` or `"yyyy-MM"`, or with `dismiss()` on cancel, when the tab is not in front or the screen is closing. Build the text with `Locale.US`.
- Safe: no Kestrel screen changes, and it follows the pattern of `showChoice`. A value that cannot be read means "now", never an exception. Cost: none.
- Test: **first** confirm on goarm that a tap on a date field does nothing in alpha177. After the build: each kind is filled, cancel leaves the field alone, turn the screen while the dialog is open. Not tested against the real thing.
- SIZE: hard

**F31. The download speed limit is not kept with small reads**
- From: C162 (R10). Checked: `core/download/RateLimiter.kt:16-33`.
- Now: whole milliseconds are cut off at every read, so 1,400 bytes at 1 MB/s count as 1 ms instead of 1.4.
- Change: keep `next` in microseconds: `next += n * 1_000_000L / rate`, compare with `clock.now() * 1000`, and wait `(next - now) / 1000 - BURST_MS`.
- Safe: off stays one check. Cost: none.
- Test: 10,000 reads of 1,400 bytes at 1 MB/s take 13.6 to 14 s of fake time.
- SIZE: simple

**F32. Two texts stay old after an action**
- From: C148 (R6), C206 (R14). Checked: `app/ui/ClearDataPanel.kt:107`, `app/ui/MiniNav.kt:239-245, 342-345`.
- Now: adding a site that is already listed ticks it, but the "keep N sites" number stays. After Android's Back the panel still says that Swoop is open.
- Change: call `refreshKeepBlock()` before the early `return` in `addSite`. In `onBackPressed` use `if (swoopUp) { swoopUp = false; barMode() }`.
- Safe: both functions exist and run in the neighbouring paths. Cost: none.
- Test: one Robolectric case each.
- SIZE: simple

**F33. WebView build: shared fields and late callbacks**
- From: C48, C133 (R3), C143 (R5), C151 (R8, R10), C152 (R8). Checked: `app/web/Tab.kt:58-59, 120-131`, `webview/web/Interceptor.kt:73-82`, `webview/BrowserActivity.kt:165, 1231`.
- Now: the request thread and the UI thread share a plain map and two plain fields. The session restore and the link menu can run after the screen was closed.
- Change: `@Synchronized` on the four `TimedHosts` functions, `@Volatile` on `isFreshPopup` and `openerHost`. Line 165: `Io.ui { if (!isDestroyed) restore(...) }`. Line 1231: return true at once when `isFinishing || isDestroyed`.
- Safe: no behaviour change on a living screen. Cost: none.
- Test: existing tests, plus `TimedHosts` from two threads.
- SIZE: simple

### B. Slow or wasteful code and memory

**F34. The tablet can ask four times for the same end of an MP4**
- From: C45, C129 (R2), C160 (R10). Checked: `gecko/web/VideoFlow.kt:604-613`, `core/media/Mp4Probe.kt:33`, `VideoFlow.kt:336` for the size path.
- Now: when an MP4's index is larger than the 4 MB that is read, the same part is asked for again up to four times, and the last answer is thrown away. The size learned here is not shown in the sheet.
- Change: ask again only when `depth < 3`, the wanted length is at most 4 MB, **and** the offset or the length differs from the request before. Otherwise stop with what is known. When the reply tells the full size, store it with `tab.media.setLength` and refresh the button as at 336.
- Safe: a file whose index is readable today is still read with the same first requests. A too large index gives "no details", as now, only sooner. Cost: up to 12 MB less data and memory traffic per such video.
- Test: a fake fetcher with a 9 MB index gets one request for that place, not four. A normal file with the index at the end gives the same result as before.
- SIZE: hard

**F35. Every press starts two more scans of the whole page**
- From: C85 (R12). Checked: `shields/names.js:15, 167-169`.
- Now: each trusted click arms two timers that both scan the page, and quick taps add up.
- Change: keep the two timer ids and `clearTimeout` both before arming them again.
- Safe: the last press still gets both scans. Cost: less processor work on pages with many taps.
- Test: ten clicks within 200 ms give two scans, not twenty.
- SIZE: simple

**F36. The playlist text is encoded every 5 seconds only to compare its length**
- From: C167 (R10). Depends on F5. Checked: `app/download/StreamStoreFiles.kt:53-55`, `core/courier/JsonStreamStore.kt:35-37`.
- Now: each save turns the whole playlist (it can be megabytes) into bytes, then sees that the file already has that length.
- Change: a `HashMap<Long, String>` with the text object saved last per id. When `last[id] === text` and the file exists, skip the encoding. Set the entry after a successful write and remove it in `delete`. F5's `saveLock` already makes the map safe.
- Safe: the first save after a start works as before. Cost: one reference per running video, and several MB less garbage per minute.
- Test: two saves with the same text object write the playlist once. A new text writes it again.
- SIZE: simple

**F37. Copying a picked file can fill the storage**
- From: C75 (R10), C82 (R12). Checked: `core/prompt/PickStore.kt:49-71`, `gecko/BrowserActivity.kt:5080`.
- Now: the free-space check before the copy is skipped when the size is unknown, so a large file is copied until the nearly full eMMC has no room.
- Change: in the copy loop, look at `root.usableSpace` every 16 MB. Under 64 MB, close, delete the part file and return null, the path a failed copy already takes.
- Safe: files with a known size are checked before as today. Cost: one cheap system call per 16 MB.
- Test: a fake root that reports 60 MB free after the first 16 MB: null, and no file is left.
- SIZE: simple

### C. GUI

Empty. Screen and settings improvements are off for this round.

### D. New features the owner asked for

**F38. A copy symbol next to each video in the Save video sheet (W1)**
- From: C7 (R7), C42 (R2), C50 (R3), C56 (R5, R6, R9), C111 (R12), C205 (R13), C158 (R10), and the extra items R3-08, R7-02, R8-01, R9-03, R9-04, R10-01.
- Checked: `app/ui/VideoPanel.kt:24-31, 154-181`, `gecko/web/VideoFlow.kt:41, 311, 324-328, 884, 897, 937, 942`, `gecko/BrowserActivity.kt:5468-5473`, `app/ui/Ui.kt:97`, `app/ui/CopyChip.kt:35` (the `ic_copy` picture already exists), `core/media/Dash.kt:178-182`.
- Now: one "Copy video address" action exists for the whole sheet. No row has its own. The emulator (hls-js demo page) showed five quality rows and no copy control on any of them.

*Change 1, `app/ui/VideoPanel.kt`.* Add two functions **with a default body** to `Listener`, so that existing users of the interface still compile:

```kotlin
/** The complete address behind this row, or null when there is none to copy. */
fun copyAddress(choice: Choice): String? = null
fun copy(choice: Choice) {}
```

In `choiceRow`, after the text column is added (line 178):

```kotlin
if (listener.copyAddress(c) != null) {
    r.addView(iconButton(ctx, R.drawable.ic_copy, "Copy link, " + c.title, pal.muted) { listener.copy(c) })
}
```

- The button is 44 dp (the default of `iconButton`) and is the last thing in the row. The text column keeps its weight of 1, so long titles still wrap.
- It appears on the main rows and on the "Other files" rows. A row that cannot be downloaded has it too, because its link is still valid.
- The button takes its own tap: the row is not selected, `render()` is not called and the sheet stays open.

*Change 2, `gecko/web/VideoFlow.kt`.*
- `StreamPick` (line 41) gets one more field at the end: `val directUrl: String? = null`.
- In `dashReady` (937 and 942) fill it with `v.media?.let { if (it.init == null) it.segments.singleOrNull()?.url else null }`. This is the address of the one file when a DASH quality is a single file.
- In the listener (324-328) add `copyAddress`: for a `MediaCandidate` its `url` (never the shortened alias), for a `StreamPick` `directUrl ?: url`, and null when the address does not start with `http://` or `https://`.
- `copy(choice)` calls the activity's `copyText(address)`. When the pick has a separate sound address, the toast is "Copied. The sound is a separate stream."
- Do not shorten, decode or re-encode the address: query, signature and fragment stay as they are.
- Leave the existing "Copy video address" action (311), the selection, the Download button, "Play" and the file name field as they are.
- Log at most the number of characters. In a private tab log nothing.

*Change 3, `gecko/BrowserActivity.kt:5468-5473`.* `copy()` reports "Copied" even when the clipboard refused. Wrap `setPrimaryClip` in try/catch, treat a missing clipboard service as a failure, and show "Copied" only on success, else "Could not copy".

*What each row copies:*

| Row | Copied link |
|---|---|
| A normal file (MP4, WebM, MP3) | The file's own address |
| An HLS quality | The playlist of exactly that quality |
| A DASH quality that is one file | That file's address |
| A DASH quality made of pieces | The manifest, the same for each quality, because no single link exists |
| A `blob:` address | No button, because the address works nowhere else |

- What could break: a listener in the tests or the WebView build: covered by the default bodies. A narrow screen: 44 dp less for the text, which wraps. `OwnerRulesTest.kt:391-394` pins `nativeTarget` and the sheet, and neither is changed.
- Limits to tell the owner: some sites accept a link only for a short time or only with the page's login, so a correct link can still fail in another app.
- Cost: under 2 KB in the APK, no library, one small view per row, nothing in the background.
- Test, `VideoPanelTest.kt` (helpers `all` 28, `clickAncestor` 31, `choice` 33):
  1. Three rows and a listener that returns an address: three buttons whose description starts with "Copy link".
  2. A tap on the second hands over the second choice, the selected row is the same as before and `Download` was not called.
  3. `copyAddress` returns null: no button.
  4. A row that cannot be downloaded still has its button.
  5. An address with `?a=1&b=%2F#t=3` arrives unchanged.
- Test on goarm with `--online`: the hls-js demo page, "Download video", copy the 720p row, paste into the address bar. The address is that quality's playlist. Then download the 480p row: works as before.
- Tablet match for the layout. The paste into another app and links from login sites are not tested against the real thing.
- SIZE: hard

### E. Organization, code quality and tests

**F39. Lab tools: two paths out of their folder, one wrong pattern**
- From: C2 (R3, R12), C19 (R12), C137 (R3, R12). Checked: `tools/sitelab/vdlkinds.py:88-92`, `tools/sitelab/mirror.js:13, 36, 39`.
- Now: a request for `/m//etc/passwd` makes the lab server read outside its folder. The mirror tool writes to a path that the mirrored page chose. A pattern with `|` is joined without brackets, so half of it matches everywhere.
- Change: in `vdlkinds.py` compare `os.path.realpath(full)` with the real folder plus `os.sep`, and answer 404 when it is outside. In `mirror.js` resolve the target with `path.resolve` and skip it when it does not start with the resolved output folder plus `path.sep`. At line 39 use `'(?:' + s.source + ')'`.
- Safe: normal lab names stay inside. Not part of the app. Cost: none.
- Test: request the path above: 404. Mirror a page with `../../x`: nothing is written outside.
- SIZE: simple

**F40. The release script goes on after a failed step**
- From: C117, C118 (R15), C149 (R7). Checked: `ship.sh:32-39, 85-87`, `tools/sync-ext-version.sh:15`.
- Now: the extension version is changed after the check point, so the change is not in it. A failed copy or checksum does not stop the release. The version script reports success when `sed` failed.
- Change: move the gecko call of `sync-ext-version.sh` before the pre-ship check point, with `|| exit 1`. Add `|| exit 1` to `mkdir`, `cp` and `sha256sum`. In `sync-ext-version.sh`, exit 1 when `sed` fails.
- Safe: a good run does the same steps. No `push:` trigger is added. Cost: none.
- Test: `bash -n` on both files. A dry run in a copy with a read-only target folder ends with an error.
- SIZE: simple

**F41. Three small faults in the measuring tools**
- From: C39, C126, C127 (R1). Checked: `tools/profile_digest.py:697`, `tools/diag_digest.py:92`, `tools/emu/soak.py:2936-2939, 3865-3866`.
- Now: the profile tool fetches without updating `origin/main`, so it can read old data. One early return in the soak test drops its results. A freeze is reported with the text of another fault.
- Change: fetch with `+refs/heads/main:refs/remotes/origin/main`, as `diag_digest.py` does. Set `self.ip_results = checks` before that return. Choose the message by the tag, "freeze" for a missing stall note.
- Safe: tools only. Cost: none.
- Test: `python3 -m py_compile` on both, and the tools' own tests where they exist.
- SIZE: simple

## Needs a screen change, not built

- **C147 (R6).** After "Proceed (unsafe)" on a certificate warning, the bottom bar still shows a lock and "Secure connection" (`app/ui/BottomDock.kt:412-415`). `app/ui/Toolbar.kt:107` already asks `bypassed()`, but the bottom bar does not. The repair is small: show the existing warning picture and text there. It is the most useful of the two, because the lock is wrong at that moment.
- **C145 (R6).** The X on a failed download deletes its partial file without the question that the other states ask (`app/ui/DownloadPopup.kt:343-344`). The condition is written that way on purpose. A question here would be a new step for the owner.

## 5. Disagreements between reviewers, and the decisions

| Subject | What they said | Decision and proof |
|---|---|---|
| C9, old update file deleted early | One calls it data loss, R3 calls it deliberate | Keep. The installer needs the room before the commit (`app/update/UpdateManager.kt:719-723, 753`), and the file can be loaded again. |
| C12, C27, C157, long addresses | Raise the limit, or keep a placeholder with a message | Raise the limit and clip the title (F12). A message would be a screen change. |
| C16, phone helper start | One says a failing step ends the service, another disputes it | The dispute is right: every step is caught (`courier/.../CourierRuntime.kt:105-137`). |
| C25, C142, file replace | R15: not atomic. R3: the rename is atomic, the danger is rare | Both are right. The first rename is atomic, the fallback is not. Only the fallback changes (F2). |
| C40, C41, doubled qualities | Repair the global set, or use the mark per tab | The mark per tab (F21). It already exists, and the global set can go. |
| C64, prompts of web pages | Build the whole family, or only date and time | Only date and time (F30). Colour, sharing and sign-in prompts have no reported need. |
| C83, C84, C86 | Three faults, or one | One item (F27), same place and same test. |
| W1, which address to copy | The short alias, or the real address | The real address. The owner asked for "the exact and complete link". |
| W1, DASH rows | Manifest for all, or the single file | The single file when there is one, else the manifest (F38). |

## 6. Left out, and why

- **Claims:** 121 claims were not kept. Each has its own line with title number, reason and file in section 9 (`REJECTED`).
- **Extra items of the ledgers without a claim number:** 63 were not kept:

| Item | Subject | Reason |
|---|---|---|
| R2-01 | Whole journal read | Once at resume |
| R3-01 | Update check state read at start | Small and needed |
| R3-02 | Compile command permitted? | A question of diagnosis, `SpeedUp.kt:78` |
| R3-03, R12-07 | Double word pairs | Frozen keyboard word list |
| R3-05 | Health report on the UI thread | Only when it is opened |
| R3-06 | Shields overrides load race | No failing case shown, `Shields.kt:23` |
| R3-07 | Local targets in the fetcher | Same as C52 |
| R5-01 | Progress after a download link | WebView build, cosmetic |
| R5-02, R5-03 | Response status, how often races happen | Remarks without a fault |
| R5-05 | Date text padding | Frozen keyboard engine |
| R6-01, R6-02, R6-03 | Address bar, CourierPrefs, GeckoPrefs | Remarks, no fault |
| R7-01 | `shell=True` in the soak tool | Own fixed strings, `soak.py:951` |
| R7-03 | SpeedProfile | The reviewer did not check it |
| R8-02 | `touched` stays set | Reset at a new turn, `TurnSettleMachine.kt:108` |
| R8-03 | Wish is not in `Tab.kt` | Remark only, see F38 |
| R9-01 | Referer cut to the origin | Rule of the engine, `GeckoFetcher.kt:31` |
| R9-02, R9-05 | Event names, old comment | No effect |
| R9-06 | Two network callbacks | Different jobs, no measured cost |
| R10-02 | Mark the clipboard as sensitive | A link is no secret, and Android 13+ only |
| R10-03 | DNS answer changes between check and use | Page never gets the answer, as C52 |
| R10-04, R10-15, R10-16 | Phone queue order, silent refusal, equal names | No failing case shown |
| R10-05, R10-06, R10-07 | Key length, tiny growth, counters | Too small to matter |
| R10-08 | Bookmark hosts as proof of data | Only offers a suggestion |
| R10-09 | `data:` and `javascript:` links | The engine refuses them at the top level |
| R10-10 | Entities in DASH addresses | Wrong: a DOM parser decodes them, `Dash.kt:77-81` |
| R10-11 | Text selection | A wish of the reviewer, not of the owner |
| R10-12 | Bench server | Test tool |
| R10-13 | Service start after boot | Phone helper, handled by its own start rule |
| R10-14 | No limit on open tabs | Sleeping tabs are light, the save is bounded by F12 |
| R10-17 | Empty catches | Style, no failing case |
| R10-18 | Restore replaces a tab opened in the first moment | WebView build. The launch link opens after it, `webview/BrowserActivity.kt:316-337` |
| R10-19, R10-20 | Same text set again, list rows not reused | No measured cost on short lists |
| R10-21 | Late clean-up task | Runs once, uses the app context |
| R12-01 | `pagetime.js:90` | No effect |
| R12-02, -03, -14, -15, -18 | Five questions | Settled in the report itself |
| R12-04, R12-05 | Host with a final dot, unused field | Rare, no effect shown |
| R12-08, R12-09, R12-10 | Lab servers | Lab only |
| R12-11 | Site list falls back to history | Deliberate, `ClearDataFlow.kt:51` |
| R12-12 | "Remember" switched off | Deliberate, `KeepSites.kt:174` |
| R12-13 | Proxy restart | Handled, `ConnectProxy.kt:85` |
| R12-19 | WebView build has no video sheet | The wish is about Kestrel G |
| R13-01 | Cost of glide typing | Frozen engine |
| R15-01 | Page sees changed preload | Known limit, `shields.js:189` |
| R15-02, R15-03, R15-04 | Average, counter after reboot, partial windows | Diagnostic or displayed numbers only |

## 7. Claims and points I could not confirm

- **C67** (exception for fingerprint protection on one site, `GeckoEngine.kt:339-350`): needs a changed build and a test site. Rejected for now, not disproved.
- **F30** (date fields): the missing code is certain. The emulator test was unclear, because I could not tell which field my taps hit. The builder checks it first.
- **R5-04** (in F16): how the engine itself shows an address with a backslash was not tested. The repair of the stored text is right in any case.
- **How often** the timing faults in F3, F5 and F7 happen is unknown. They follow from the code and were not seen live.
- **C46 and C115**: the code reads as described, but no effect was measured.
- **C69** (saved state in the WebView build) needs a check on the device.

**Tools used:** `vps status`, `vps emu start` (goarm, with and without `--online`), `install`, `launch`, taps, `ui`, `shot`, `crashes` and `stop`.
- Shown: the released alpha177 starts on the tablet match, the Save video sheet lists five qualities on the hls-js demo page without a copy control on a row, and no crash was listed.
- Not tested: any change in this plan (no builds were allowed), the real tablet, the phone helper on a real phone, sites with a login, and the WebView build.
- Left behind: one picture, `/tmp/p015-inputs.png` on the server, made by `vps emu shot`. I could not remove it from here. It shows only a public test form.

## 8. Coverage check

- **Wish W1** → F38. No other wish was given.

| Report | Claims | Kept or merged into | Left out | Extra items |
|---|---|---|---|---|
| R1 | 3 | F41 | 0 | none |
| R2 | 12 | F6, F17, F21, F22, F34, F38 | 3 | 1 out |
| R3 | 24 | F1, F2, F9, F20, F21, F33, F38, F39 | 14 | 2 kept (F1, F38), 6 out |
| R4 | failed | nothing to read | | |
| R5 | 7 | F7, F8, F16, F21, F33, F38 | 1 | 1 kept (F16), 4 out |
| R6 | 5 | F32, F38; two need a screen change | 1 | 3 out |
| R7 | 2 | F38, F40 | 0 | 1 kept (F38), 2 out |
| R8 | 11 | F13, F33 | 8 | 1 kept (F38), 2 out |
| R9 | 4 | F26, F38 | 2 | 2 kept (F38), 4 out |
| R10 | 43 | F12, F14, F17, F19, F21, F30, F31, F33, F34, F36, F37, F38 | 28 | 1 kept (F38), 20 out |
| R11 | failed | nothing to read | | |
| R12 | 71 | F5, F10, F12, F24, F27, F28, F29, F35, F37, F38, F39 | 54 | 3 kept (F5, F10, F29), 16 out |
| R13 | 3 | F38 | 2 | 1 out |
| R14 | 12 | F3, F4, F11, F15, F23, F32 | 2 | none |
| R15 | 27 | F1, F2, F12, F13, F16, F18, F20, F25, F40 | 12 | 1 kept (F1), 4 out |
| R16 | failed | nothing to read | | |

A claim that several reviewers made is counted once for each of them, so the columns add up to more than 208.

## 9. Claims

C1 | USED | F1
C2 | USED | F39
C3 | USED | F20
C4 | REJECTED | documented owner decision (public development key), app/build.gradle.kts:9-10
C5 | REJECTED | only a diagnostic count, app/diag/Health.kt:153
C6 | USED | F16
C7 | USED | F38
C8 | USED | F13
C9 | REJECTED | deliberate, the installer needs the room before the commit, UpdateManager.kt:719-753
C10 | USED | F14
C11 | USED | F14
C12 | USED | F12
C13 | REJECTED | strangers are refused before anything is read, ConnectProxy.kt:101-107
C14 | REJECTED | the owner's own file, errors are caught on the IO lane, BackupCodec.kt:84, Io.kt:39
C15 | USED | F19
C16 | REJECTED | every start step is caught, CourierRuntime.kt:105-137
C17 | USED | F17
C18 | USED | F24
C19 | USED | F39
C20 | USED | F5
C21 | USED | F3
C22 | USED | F4
C23 | USED | F3
C24 | USED | F15
C25 | USED | F2
C26 | USED | F20
C27 | USED | F12
C28 | USED | F16
C29 | USED | F16
C30 | MERGED | C8
C31 | REJECTED | diagnostic number only, CpuMeter.kt:176
C32 | USED | F16
C33 | REJECTED | diagnostic label only, LastRun.kt:279
C34 | USED | F18
C35 | USED | F18
C36 | REJECTED | needs the switch-off in the same moment as the first load, nothing is sent while off, LiveDiag.kt:390
C37 | REJECTED | diagnostic counters only, LiveDiag.kt:437
C38 | USED | F16
C39 | USED | F41
C40 | USED | F21
C41 | USED | F21
C42 | MERGED | C7
C43 | USED | F17
C44 | USED | F17
C45 | USED | F34
C46 | REJECTED | no fault shown, streams have their own worker limits, StreamEngine.kt:644
C47 | USED | F6
C48 | USED | F33
C49 | REJECTED | once per tap on Clear or Quit, the wipe must finish before the exit, webview/BrowserActivity.kt:214-218, 826, 847
C50 | MERGED | C7
C51 | REJECTED | one small write after a tap, PhoneBackend.kt:186-204
C52 | REJECTED | the page can load the address itself and never gets the answer, DownloadController.kt:314, 341
C53 | USED | F9
C54 | REJECTED | the lab never asks for suffix ranges, soaklab.py:791
C55 | REJECTED | the lab never asks for suffix ranges, vidlab_srv.py:271
C56 | MERGED | C7
C57 | USED | F7
C58 | USED | F8
C59 | REJECTED | only a message is lost, the next look offers the update again, InstallResultReceiver.kt:13
C60 | REJECTED | a doubled listener only refreshes twice, UpdateManager.kt:419, 456
C61 | MERGED | C49
C62 | REJECTED | only a counter on the cold-start path, background.js:328
C63 | REJECTED | needs the random extension address and a real tap, background.js:690
C64 | USED | F30
C65 | REJECTED | deliberate delay so that the first page is not slowed, SiteFixes.kt:24
C66 | REJECTED | deliberate privacy choice, a new question would be a screen change, TabDelegates.kt:402
C67 | REJECTED | could not be confirmed without a changed build, GeckoEngine.kt:339-350
C68 | REJECTED | must finish before the first WebView is made, App.kt:12-18
C69 | REJECTED | the saved state is restored, a loss was not shown, AndroidManifest.xml:51
C70 | REJECTED | pop-ups are refused on purpose, TabDelegates.kt:338
C71 | REJECTED | only the paired phone's address is used, SocketHttp.kt:150-159
C72 | REJECTED | only the paired phone answers, CourierClient.kt:64-72
C73 | USED | F14
C74 | REJECTED | fixed set of lists with a size limit, a memory failure keeps the old lists, FilterUpdater.kt:211, 258
C75 | USED | F37
C76 | REJECTED | needed for the fall-back to the tablet, PhoneBackend.kt:435
C77 | REJECTED | the extra only opens the update that the app verified itself, gecko/BrowserActivity.kt:1276
C78 | REJECTED | deliberate, for the owner's own move to a new phone, courier AndroidManifest.xml:16
C79 | REJECTED | lab-tuned path, only when the old process takes over 5 s and the person taps, RestartActivity.kt:20-27
C80 | REJECTED | this is the purpose of the feature, the copy is always checked again, background.js:1331-1345
C81 | REJECTED | transport streams carry no rotation, one conversion at a time, Remuxer.kt:141-147
C82 | MERGED | C75
C83 | USED | F27
C84 | USED | F27
C85 | USED | F35
C86 | USED | F27
C87 | REJECTED | no harm, only no saving, decoclips.js:110
C88 | REJECTED | wrong, every byte is checked first, CosmeticIndex.kt:253
C89 | USED | F29
C90 | REJECTED | desktop tool with its own lists, ListCompiler.kt:80-93
C91 | REJECTED | lab server, adlab.py:185
C92 | REJECTED | lab with made-up passwords, fieldlab.py:47
C93 | REJECTED | lab tool, no effect on the app, mirror.js:29
C94 | REJECTED | lab tool, no effect on the app, mirror.js:13
C95 | REJECTED | lab tool, no effect on the app, mirror.js:21
C96 | REJECTED | lab tool, no effect on the app, realfinder.js:21
C97 | REJECTED | lab tool, no effect on the app, realnames.js:48
C98 | REJECTED | lab server with short clips, vdlkinds.py:91
C99 | REJECTED | lab server, serve.py:13
C100 | REJECTED | lab tool, no effect on the app, reqbench.js:70
C101 | REJECTED | lab tool, no effect on the app, reqbench.js:93
C102 | REJECTED | lab server, soaklab.py:922
C103 | REJECTED | lab server, soaklab.py:51
C104 | REJECTED | lab tool, no effect on the app, yt_live.js:32
C105 | REJECTED | lab tool, no effect on the app, realfinder.js:89
C106 | REJECTED | lab tool, no effect on the app, realfinder.js:34
C107 | REJECTED | lab tool, no effect on the app, reqbench.js:31
C108 | REJECTED | lab server, soaklab.py:973
C109 | REJECTED | the phone never gets accounts, JsonRecStore.kt:13
C110 | USED | F10
C111 | MERGED | C7
C112 | USED | F3
C113 | USED | F3
C114 | USED | F3
C115 | REJECTED | no failing case shown, StreamEngine.kt:651
C116 | USED | F23
C117 | USED | F40
C118 | USED | F40
C119 | REJECTED | WebView build only, the noise is random per session, shields.js:44
C120 | REJECTED | needs two sends within moments, KeyboardFlow.kt:64-71
C121 | USED | F25
C122 | REJECTED | tile of the WebView build, unusual ports only, BrowserDb.kt:79-90
C123 | REJECTED | the next state change writes again, TabStateStore.kt:72
C124 | REJECTED | one late tick at most, CpuMeter.kt:66
C125 | REJECTED | diagnostic note, needs a write in the same moment, LastRun.kt:217
C126 | USED | F41
C127 | USED | F41
C128 | USED | F22
C129 | USED | F34
C130 | REJECTED | diagnostic count only, DiagJournal.kt:55
C131 | REJECTED | one small entry per run, SideTrack.kt:94
C132 | USED | F21
C133 | USED | F33
C134 | REJECTED | desktop tool, GlideLexiconCompiler.kt:22-34
C135 | REJECTED | desktop tool, ListCompiler.kt:24-36
C136 | REJECTED | wording of a lab log, adlab.py:151
C137 | USED | F39
C138 | REJECTED | no lab page sends that request, soaklab.py:928
C139 | REJECTED | sometimes giving the true number is part of the noise, shields.js:144
C140 | REJECTED | one folder check at the first use, StreamStoreFiles.kt:15
C141 | REJECTED | rare, only small parts that were not joined yet, StreamStoreFiles.kt:38
C142 | USED | F2
C143 | MERGED | C133
C144 | REJECTED | wrong, the delete action needs this permission, UpdateManager.kt:818-822
C145 | REJECTED | needs a screen change, deliberate condition, DownloadPopup.kt:343-344
C146 | REJECTED | the title sits in the weighted column and is short, VideoPanel.kt:172-178
C147 | REJECTED | right, but needs a screen change, BottomDock.kt:412-415
C148 | USED | F32
C149 | USED | F40
C150 | REJECTED | no effect, both paths of finish() do the same, TurnSettleMachine.kt:194-202
C151 | USED | F33
C152 | USED | F33
C153 | REJECTED | only a flag for a later message, UpdateManager.kt:749
C154 | USED | F26
C155 | REJECTED | the lab tests the read-back, not the emoji, cpf2lab.py:32
C156 | REJECTED | only when Diagnostics is opened, on the IO lane, StorageInfo.kt:68
C157 | MERGED | C12
C158 | USED | F38
C159 | REJECTED | cleared when the page is left, VideoFlow.kt:109
C160 | USED | F34
C161 | REJECTED | only names of 250 bytes and more that are saved twice, FileNames.kt:172-178
C162 | USED | F31
C163 | REJECTED | not reachable from the app, SiteAccounts.kt:79-84, 106
C164 | REJECTED | same path as C13, strangers are refused first, ConnectProxy.kt:101-107
C165 | REJECTED | guarded second load, refused as a risk in an earlier audit, vfind.js:5
C166 | REJECTED | deliberate order, data before record, Engine.kt:894-901
C167 | USED | F36
C168 | REJECTED | tiny write on the phone, CourierHost.kt:195
C169 | REJECTED | no cost while the phone sleeps, CourierService.kt:52
C170 | REJECTED | WebView build, eight tiles only, webview/BrowserActivity.kt:893
C171 | REJECTED | needs a new library, PlayerFactory.kt:46
C172 | USED | F24
C173 | REJECTED | the background page is always there, content.js:388, 426
C174 | REJECTED | rare, the clip then simply plays, decoclips.js:52-57, 85
C175 | USED | F28
C176 | USED | F28
C177 | REJECTED | pages with an IPv6 address only, engine.js:325
C178 | REJECTED | pages with an IPv6 address only, FilterSet.kt:523-539
C179 | REJECTED | private file of the app, FilterSetCodec.kt:147
C180 | REJECTED | no list in use names such a rule, QueryRules.kt:138
C181 | REJECTED | desktop tool, GlideLexiconCompiler.kt:45
C182 | REJECTED | the script always passes both values, ListCompiler.kt:38
C183 | REJECTED | desktop tool that writes to its own folder, ListCompiler.kt:85
C184 | REJECTED | printed text only, ListCompiler.kt:63
C185 | REJECTED | the script makes the folder first, ListCompiler.kt:40
C186 | REJECTED | not part of the tests, prints 0 requests, real-diff.js:15-29
C187 | REJECTED | test helper, no effect on the app, seekbar-lib.js:47
C188 | REJECTED | test helper, no effect on the app, seekbar-lib.js:80
C189 | REJECTED | test helper, no effect on the app, videobar-lib.js:41
C190 | REJECTED | test helper, no effect on the app, videobar-lib.js:110
C191 | REJECTED | test helper, no effect on the app, videobar-lib.js:75
C192 | REJECTED | test helper, no effect on the app, videobar-lib.js:59
C193 | REJECTED | lab server, no effect on the app, guardlab.py:531
C194 | REJECTED | lab server, no effect on the app, soaklab.py:651
C195 | REJECTED | lab server, no effect on the app, soaklab.py:844
C196 | REJECTED | lab server, no effect on the app, vidlab_srv.py:12
C197 | REJECTED | lab server, no effect on the app, vidlab_srv.py:102
C198 | REJECTED | lab tool, no effect on the app, yt_probe.js:44
C199 | REJECTED | lab tool, no effect on the app, yt_seek.js:29
C200 | REJECTED | lab server, no effect on the app, guardlab.py:512
C201 | REJECTED | the phone never gets accounts or private downloads, JsonStreamStore.kt:52
C202 | MERGED | C71
C203 | REJECTED | damaged files only, Fmp4Demux.kt:375
C204 | REJECTED | damaged playlists only, Hls.kt:233
C205 | MERGED | C7
C206 | USED | F32
C207 | USED | F11
C208 | REJECTED | absurd number from a broken playlist only, QualityLabel.kt:18

SCORE 1 | right 3 | wrong 0 | alone 3
SCORE 2 | right 10 | wrong 0 | alone 8
SCORE 3 | right 23 | wrong 1 | alone 10
SCORE 4 | right 0 | wrong 0 | alone 0
SCORE 5 | right 6 | wrong 1 | alone 3
SCORE 6 | right 4 | wrong 1 | alone 3
SCORE 7 | right 2 | wrong 0 | alone 1
SCORE 8 | right 8 | wrong 3 | alone 5
SCORE 9 | right 4 | wrong 0 | alone 3
SCORE 10 | right 35 | wrong 8 | alone 31
SCORE 11 | right 0 | wrong 0 | alone 0
SCORE 12 | right 67 | wrong 3 | alone 57
SCORE 13 | right 3 | wrong 0 | alone 2
SCORE 14 | right 11 | wrong 1 | alone 11
SCORE 15 | right 25 | wrong 2 | alone 20
SCORE 16 | right 0 | wrong 0 | alone 0

BUILD DECISION: GO

---- SECOND CHECK (another agent, in a fresh chat, who read the code and took no part in the report) ----
Weigh every line of it. An item marked WRONG: check it in the code yourself and do not build it if the check is right. RISKY: build it only once you have checked what it names. A claim marked ACTUALLY REAL was rejected by the report: check it, and fix it if it is real. It is no permission for anything else. Your last message has a short part called "The second check": one line for each WRONG, RISKY and ACTUALLY REAL saying what you found and did.

Still on the check: I'm first listing which rejected claims were marked serious, then checking each in the code.

Part 1: rejected and unconfirmed claims first, starting with C4, C5 and C9.

- **C74: STILL REJECTED.** The source list is fixed and size-capped, and an out-of-memory during compile or save is caught, keeping the old lists (`FilterUpdater.kt:258-278`).

- **C81: STILL REJECTED.** The converter only takes `ts` (`Remuxer.kt:38`), which carries no rotation, and `verify` reads an MP4 whose picture track was added first.

- **C88: STILL REJECTED.** Any byte of 0x80 or higher sends the whole selector to `keysOf` before any ASCII key is added (`CosmeticIndex.kt:253-256`), so the claimed spurious prefix cannot happen.

- **F15: CONFIRMED.** When `miniNav` exists, only `forgetLearned()` runs, and its `glide?.forgetAll()` is a no-op with Swoop (`MiniNav.kt:305, 407`), so the file stays (`BrowserActivity.kt:3916`).

- **F23: CONFIRMED.** `AudioFrames.kt:127` indexes a three-entry array with a two-bit value.

- **F7: CONFIRMED.** The tick calls plain `stopSelf()` (`DownloadService.kt:65`). `stopSelfResult` with the newest id refuses when another start is already on its way.

- **F9: CONFIRMED.** One probe thread (`DownloadController.kt:300-303`), and the read loops at 329 and 359 have no total limit.

- **F10: CONFIRMED.** `streamJson`/`streamOf` (`PhoneBackend.kt:453-463`) drop all five fields that `StreamSource` carries (`StreamEngine.kt:58-65`).

- **F11: CONFIRMED.** `applyName` (line 782) overwrites the name storage gave, then line 786 reopens the same file.

F25 CONFIRMED: history is asked for only `limit - out.size` rows before `distinctBy` (lines 107-109), so bookmarked pages also in history use up slots and leave suggestions short.

F41 CONFIRMED: `fetch -q origin main` (profile_digest.py:697) need not move `origin/main` in a single-branch clone of another branch. The early return at soak.py:2939 skips `self.ip_results` (3057), and line 3866 says "while in front" even for the freeze case.

All 41 fix items are checked: none is WRONG, and F4, F14 and F36 are RISKY. The one dispute is R10-04.

I checked by reading the code only. I ran `vps status` once, which showed the emulator and build slots free and my access as read-only. I did not use the emulator, ran no builds or tests, and edited nothing, so none of this is tested on a device.

CHECK RESULT: DISPUTED 1
```
