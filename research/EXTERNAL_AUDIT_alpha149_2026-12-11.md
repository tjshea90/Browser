# Kestrel Browser — Read-Only Code Audit

- **Repository**: `github.com/tjshea90/browser` (`https://github.com/tjshea90/browser`)
- **Verified Commit / Tag**: `124fe25c744309e797a64152e872f73d6ea3d90a` (`origin/claude/eloquent-tesla-o4mds2`, `kestrel-g-v0.3.0-alpha149-3-g124fe25c`; release commit `f88a0b3e` = tag `kestrel-g-v0.3.0-alpha149`, `versionCode = 250`)
- **Engine Note**: `geckoapp/build.gradle.kts:19` builds against **GeckoView `162.0.20261204170453`** (`webcompatVersion = "162.0"`, upgraded in alpha142; audit prompt referenced 161), `media3Version = "1.11.1"`, `geckoAbi = "armeabi-v7a"`, `minSdk = 29`, `targetSdk = 36`.
- **Target Hardware**: Unrooted 32-bit Android 10 Go tablet (`alps 711`) — MediaTek MT8168B (quad Cortex-A53), Mali-G52, 2 GB RAM, 128 MB heap class, 564 dp (600×973 px @ 170 dpi), no Google Play Services.
- **Audit Scope**: Active GeckoView browser sources (`geckoapp`, `app`, `shared-android`, `core`, `kestrel-shields` WebExtension JS/JSON/manifest). Strictly read-only; no files in the repository were modified. Recent fixes and deliberately deferred items from alpha143–alpha149 were excluded.

---

## Summary of Findings

| Severity | Count | Categories |
| --- | :---: | --- |
| **P0 Critical** | 0 | — |
| **P1 High** | 2 | RAM/GC & Bug/Race (1), Bug/Race (1) |
| **P2 Medium** | 7 | Battery & CPU/Jank (2), CPU/Jank & Efficiency (1), RAM/GC (1), CPU/Jank & RAM/GC (1), CPU/Jank (1), Efficiency / CPU (1) |
| **P3 Low** | 3 | CPU/Jank (2), Efficiency / Battery (1) |
| **Total** | **12** | |

| ID | Severity | Category | Location | Summary |
| --- | --- | --- | --- | --- |
| P1-1 | P1 High | RAM/GC & Bug/Race | `BrowserActivity.kt`, `LiveDiag.kt` | Destroyed `BrowserActivity` leaked by 3 process-wide singletons (`orientationController`, `ShieldsBridge`, `LiveDiag`) |
| P1-2 | P1 High | Bug/Race | `kestrel-shields/background.js` | Stale `cfgFlags` and `procCache` after per-site Shields toggle or Settings change + reload |
| P2-1 | P2 Medium | Battery & CPU/Jank | `NativePlayerActivity.kt` | `ticker` keeps firing at 1 Hz (or 4 Hz) while paused / screen off |
| P2-2 | P2 Medium | CPU/Jank & Efficiency | `DownloadController.kt`, `Io.kt` | Blocking HTTP media probes (up to 35 s timeout) run on single-threaded nice-13 `Io.exec`, head-of-line blocking DB/UI I/O |
| P2-3 | P2 Medium | RAM/GC | `FilterUpdater.kt` | `FilterSetBuilder` stays pinned in heap across `build()`, `write()`, and round-trip `read()` (3× peak heap on 128 MB class) |
| P2-4 | P2 Medium | CPU/Jank & RAM/GC | `kestrel-shields/background.js` | Blocking `onHeadersReceived` + `filterResponseData` on broad `JSON_WORDS` substrings copies/scans SPA XHRs on parent main thread |
| P2-5 | P2 Medium | CPU/Jank & Battery | `kestrel-shields/player.js` | Fullscreen `putAway()` walks up to 4,000 DOM nodes + 21-selector `CHROME` query every 900 ms for the entire video |
| P2-6 | P2 Medium | CPU/Jank | `kestrel-shields/decoclips.js` | `scroll` listener schedules `setTimeout(tick, 0)` on every scroll event on every page/iframe even with zero videos |
| P2-7 | P2 Medium | Efficiency / CPU | `CpuMeter.kt` | Rescans `/proc` and re-opens `/proc/<pid>/cmdline` for every non-Kestrel PID every 5 s; recompiles `Regex` per `short()` call |
| P3-1 | P3 Low | CPU/Jank | `BrowserActivity.kt` | Redundant `enforceLiveLimit()` + synchronous `/proc/meminfo` & `getMemoryInfo()` IPC on UI thread during tab open/switch |
| P3-2 | P3 Low | CPU/Jank | `InlinePlayer.kt`, `NativePlayerActivity.kt` | Synchronous `MediaCodecList(ALL_CODECS)` Binder IPC on main thread on every video start just for logging |
| P3-3 | P3 Low | Efficiency / Battery | `ScrollBoost.kt` | Retries unreadable `/sys/devices/system/cpu/...` 80 times per session even when `experiment == false` |

---

## P1 High Findings

### P1-1. Destroyed `BrowserActivity` leaked by three process-wide singletons (`orientationController`, `ShieldsBridge`, `LiveDiag`)
- **Severity**: P1 High
- **Category**: RAM/GC & Bug/Race
- **Files & Lines**:
  - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:589-598`, `701-702`, `1011-1035`
  - `app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:60-61`, `108`, `145`, `151`
- **Verbatim Code**:
  ```kotlin
  // BrowserActivity.kt:589-598
  GeckoEngine.runtime(this).orientationController.delegate = object : OrientationController.OrientationDelegate {
      override fun onOrientationLock(orientation: Int): GeckoResult<AllowOrDeny>? = GeckoResult.fromValue(if (fsTurner.siteLocked(orientation)) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
      override fun onOrientationUnlock() { fsTurner.siteUnlocked() }
  }
  ...
  ShieldsBridge.install(this, ShieldsBridge({ prefs }, { tabForPage(it) }, { shieldCountChanged(it) }, ...))

  // BrowserActivity.kt:701-702
  app.kestrel.browser.diag.LiveDiag.setExtraFacts { liveDiagExtraFacts() }
  app.kestrel.browser.diag.LiveDiag.onFront { liveDiagSnapshot() }

  // LiveDiag.kt:151
  fun onBack() { inFront = false }

  // BrowserActivity.kt:1024-1034 (onDestroy)
  for (t in tabs) { try { t.session?.close() } catch (e: Exception) { /* already gone */ }; t.session = null }
  try { privateAnchor?.close() } catch (e: Throwable) { /* gone */ }; privateAnchor = null
  UpdateManager.beforeInstallScreen = null
  super.onDestroy()
  ...
  if (!isChangingConfigurations) {
      if (isFinishing) KeepReadyService.stop(applicationContext, "closed")
      ProcessLife.uiAlive = false; ProcessLife.uiVisible = false; ProcessLife.maybeExit(if (isFinishing) 2000L else 120_000L)
  }
  ```
- **Issue & Hardware Impact**:
  `BrowserActivity` attaches closures capturing `this@BrowserActivity` (and `fsTurner`, which holds `BrowserActivity`) to three process-wide singletons:
  1. `GeckoEngine.runtime(this).orientationController.delegate`
  2. `ShieldsBridge.install(...)` (which registers `ext.setMessageDelegate(bridge, "kestrel")` on the singleton `WebExtension` with 30+ `BrowserActivity` lambdas)
  3. `LiveDiag.setExtraFacts` and `LiveDiag.onFront` (`LiveDiag.onBack()` only flips `inFront = false` and never clears `extraFacts` or `snapshotSupplier`).
  `onDestroy()` cleans up `UpdateManager`, `NetworkMonitor`, and `kbProbe`, but never detaches any of these three singletons. When Android destroys `BrowserActivity` (memory reclaim, configuration change, or backgrounding while `DownloadService` or the 2-minute `ProcessLife.maybeExit(120_000L)` window keeps the process alive), the entire destroyed `BrowserActivity`—including `KestrelGeckoView`, `HomeView`, `TabGrid`, `MiniNav`, `InlineHost`, `VideoFlow`, and tab thumbnail `Bitmap`s—remains strongly pinned in the 128 MB Dalvik/ART heap. Worse, a queued `LiveDiag.sendTask` (2-minute delay) or late WebExtension message can still invoke lambdas against the destroyed Activity.
- **Minimal Fix**:
  1. In `BrowserActivity.onDestroy()`, clear `GeckoEngine.runtimeOrNull()?.orientationController?.delegate = null`, add a `ShieldsBridge.detach(this)` that clears the message delegate only if it is still the installed instance (`if (currentBridge === bridge) { ext.setMessageDelegate(null, "kestrel"); currentBridge = null }`), and call a new `LiveDiag.clearActivityCallbacks()` (setting `extraFacts = null`, `snapshotSupplier = null`, and cancelling `sendTask` if desired—or guarding `sendTask` when `snapshotSupplier == null`).
  2. Keep `ShieldsBridge.install(...)` storing a reference to the newly installed bridge so an old activity's `onDestroy()` during recreation cannot clobber a new activity's bridge.

---

### P1-2. Stale `cfgFlags` and `procCache` after per-site Shields toggle or Settings change + reload
- **Severity**: P1 High
- **Category**: Bug/Race
- **Files & Lines**:
  - `geckoapp/src/main/assets/kestrel-shields/background.js:375-377`, `726`, `756`
- **Verbatim Code**:
  ```javascript
  // background.js:375-377
  var f = cfgFlags.get(host);
  if (f !== undefined) return Promise.resolve(answer(f, true));
  return askCfg(host).then(function () { var g = cfgFlags.get(host); return answer(g || 0, g !== undefined); });

  // background.js:726 (main_frame onBeforeRequest)
  if (h) { cfgMode.delete(h); cfgAt.delete(h); cssCache.delete('t|' + h); askCfg(h); } // a Shields switch may have changed: ask again. Not awaited - the answer beats the document's first bytes over a hotspot

  // background.js:756
  function noteGeneration(g) { g = g > 0 ? g : 0; if (g !== cssGen) { cssGen = g; cssCache.clear(); slReset(); } }
  ```
- **Issue & Hardware Impact**:
  When the user toggles Shields for a site or changes a Settings flag (popup guard, ad skipper, seekbar tap, video press-to-play gate, Kestrel video bar, decorative clip cap) and reloads the page, `main_frame` `onRequest` deletes `cfgMode.delete(h)` and `cfgAt.delete(h)` and fires an async `askCfg(h)`—but **does not delete `cfgFlags.delete(h)`** (nor `procCache.delete(h)`). Because `guardAnswer(host)` checks `cfgFlags.get(host)` first and immediately returns `Promise.resolve(answer(f, true))` whenever it is defined, content scripts loading at `document_start` / `document_idle` on the reloaded page receive the **old** flags while `askCfg(h)` is still in flight (especially on a fast local cache/bfcache hit or when `askCfg` is queued behind other native bridge work on Cortex-A53). Similarly, `noteGeneration(g)` clears `cssCache` and `slReset()` on filter list updates, but leaves `procCache` stale until TTL expiry.
- **Minimal Fix**:
  1. On `background.js:726`, also delete `cfgFlags.delete(h)` and `procCache.delete(h)` before calling `askCfg(h)` so `guardAnswer(host)` awaits the in-flight `cfgWait` promise for the fresh flags.
  2. In `noteGeneration(g)` (`background.js:756`), also call `procCache.clear()`.

---

## P2 Medium Findings

### P2-1. `NativePlayerActivity.ticker` keeps firing at 1 Hz (or 4 Hz) while paused / screen off
- **Severity**: P2 Medium
- **Category**: Battery & CPU/Jank
- **Files & Lines**:
  - `geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt:103-109`, `403`, `407-413`, `428`
- **Verbatim Code**:
  ```kotlin
  // NativePlayerActivity.kt:103-109
  private val ticker = object : Runnable {
      override fun run() {
          sample()
          player?.let { pl -> if (pl.playWhenReady && pl.playbackState != Player.STATE_ENDED && pl.playbackState != Player.STATE_IDLE) app.kestrel.browser.download.DownloadController.filmPlaying() }
          main.postDelayed(this, if (model.shown) 250L else 1000L)
      }
  }

  // NativePlayerActivity.kt:403, 407-413
  override fun onResume() { super.onResume(); if (::turner.isInitialized) turner.resumed() }

  override fun onPause() {
      try { player?.pause() } catch (e: Throwable) { /* gone */ }
      if (::turner.isInitialized) turner.paused()
      sample()
      super.onPause()
  }
  ```
- **Issue & Hardware Impact**:
  `onPause()` pauses ExoPlayer, but never removes `ticker` (or `controlsTick`) from `main`; `main.removeCallbacks(ticker)` only runs in `onDestroy()` (line 428). Whenever the user locks the tablet screen or switches away from `NativePlayerActivity`, `ticker` continues waking the main looper every 1,000 ms (or every **250 ms** if the player controls were visible when paused!), running `sample()` -> `model.onSample()` -> `controls.update()` indefinitely. On a 2 GB Android 10 Go tablet, continuous 1–4 Hz UI-thread wakeups prevent CPU idle sleep and drain battery whenever the player is left backgrounded.
- **Minimal Fix**:
  In `onPause()`, call `main.removeCallbacks(ticker)` and `main.removeCallbacks(controlsTick)`. In `onResume()`, re-arm `ticker` (`main.removeCallbacks(ticker); main.post(ticker)`) when `player != null`.

---

### P2-2. Blocking HTTP media probes run on the single-threaded, nice-13 `Io.exec` lane, head-of-line blocking DB and UI I/O
- **Severity**: P2 Medium
- **Category**: CPU/Jank & Efficiency
- **Files & Lines**:
  - `app/src/main/kotlin/app/kestrel/browser/download/DownloadController.kt:294-353`
  - `app/src/main/kotlin/app/kestrel/browser/Io.kt:17-20`
- **Verbatim Code**:
  ```kotlin
  // Io.kt:17-20
  private val pool = ThreadPoolExecutor(
      1, 1, 20, TimeUnit.SECONDS, LinkedBlockingQueue(),
      ThreadFactory { r -> Thread(r, "kestrel-io").apply { priority = Thread.NORM_PRIORITY - 2; isDaemon = true } },
  ).also { it.allowCoreThreadTimeOut(true) }

  // DownloadController.kt:297, 303, 324, 330
  fun fetchTextFinal(...) {
      ...
      Io.exec {
          ...
          val resp = f.open(FetchRequest(url, -1, -1, null, headers, 15_000, 20_000, priv))
  ```
- **Issue & Hardware Impact**:
  `DownloadController.fetchTextFinal` and `DownloadController.fetchBytes` execute synchronous network I/O with a 15 s connect timeout + 20 s read timeout (and up to 4 MB / 8 MB reads) on `Io.exec`, which is a **single-threaded** (`1, 1`), nice-13 (`BACKGROUND` cgroup) executor shared with `BrowserDb` writes, `ThumbStore`, `LastLook`, `LiveDiag.save()`, `CpuMeter`, and `FilterUpdater`. On a video page, `VideoFlow.maybe()` can issue up to 12 probes (each retrying multiple header sets), plus `lookNow()` and `verifyNow()` probes. Over a flaky carrier hotspot, a single stalled probe blocks the entire `kestrel-io` queue for up to 35 seconds, delaying history/bookmark persistence, thumbnail writes, and diagnostics.
- **Minimal Fix**:
  Give `DownloadController` probes a small dedicated bounded daemon executor (e.g., `ThreadPoolExecutor(0, 2, 15, TimeUnit.SECONDS, LinkedBlockingQueue())` with nice 9 / normal-low priority) instead of `Io.exec`, keeping disk/SQLite I/O isolated from slow network timeouts.

---

### P2-3. `FilterUpdater.runLocked` pins `FilterSetBuilder` in heap across `build()`, `write()`, and round-trip `read()`
- **Severity**: P2 Medium
- **Category**: RAM/GC
- **Files & Lines**:
  - `app/src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt:235-256`
- **Verbatim Code**:
  ```kotlin
  // FilterUpdater.kt:235-256
  val builder = FilterSetBuilder()
  try {
      for (s in sources) File(srcDir, s.id + ".txt").bufferedReader(Charsets.UTF_8).use { r -> builder.addAbpList(s.id, s.category, r.lineSequence(), s.trusted) }
  } catch (oom: OutOfMemoryError) {
      return Result.Failed("Not enough memory to build the lists; kept the current ones")
  }
  val fs = builder.build()
  val active = Engine.peek() ?: Engine.awaitLoaded(ctx, 60_000L)
  ...
  val data = FilterSetCodec.write(fs)
  FilterSetCodec.read(data) // must round-trip, or it never ships
  ...
  ScriptletSummary.write(ctx, builder.report.scriptletSummary())
  Engine.swap(fs, "updated list")
  ```
- **Issue & Hardware Impact**:
  Because `builder.report.scriptletSummary()` is not read until line 255, the local variable `builder` (holding intermediate maps/lists for ~210,598 network rules + cosmetic rules + scriptlets) remains strongly reachable on the stack simultaneously with: (1) `fs = builder.build()`, (2) `active` (the currently loaded `FilterSet`), (3) `data = FilterSetCodec.write(fs)` (a multi-MB `ByteArray`), and (4) the temporary `FilterSet` allocated by `FilterSetCodec.read(data)`. On a **128 MB heap class** 32-bit device, holding `builder` + 3 `FilterSet` instances + the serialized byte array simultaneously triggers heavy ART stop-the-world GC pauses or `OutOfMemoryError` (note also that the `OutOfMemoryError` catch at line 238 does not cover `build()`, `write()`, or `read()`, falling through to the generic `Throwable` catch at line 165).
- **Minimal Fix**:
  Scope `builder` inside a helper function or block that returns `Pair(builder.build(), builder.report.scriptletSummary())` so `builder` is immediately eligible for GC before `Engine.awaitLoaded()`, `FilterSetCodec.write(fs)`, and `FilterSetCodec.read(data)`. Wrap `build()`/`write()`/`read()` in the `OutOfMemoryError` handler as well.

---

### P2-4. Blocking `onHeadersReceived` + `filterResponseData` on overly broad `JSON_WORDS` substrings
- **Severity**: P2 Medium
- **Category**: CPU/Jank & RAM/GC
- **Files & Lines**:
  - `geckoapp/src/main/assets/kestrel-shields/background.js:1136-1208`
- **Verbatim Code**:
  ```javascript
  // background.js:1136-1140, 1178-1192
  var JSON_MAX = 262144, JSON_PER_PAGE = 24, JSON_MAX_URLS = 12;
  var JSON_WORDS = ['video', 'player', 'config', 'playlist', 'manifest', 'media', 'embed', 'stream', 'vod', 'clip', 'oembed', 'sources', 'metadata'];
  ...
  var f = browser.webRequest.filterResponseData(d.requestId), chunks = [], total = 0, over = false;
  f.ondata = function (e) {
    ...
    f.write(e.data);
    if (!over) { total += e.data.byteLength; if (total > JSON_MAX) { over = true; chunks = []; } else chunks.push(new Uint8Array(e.data.slice(0))); }
  };
  f.onstop = function () {
    ...
    var all = new Uint8Array(total), at = 0;
    for (var c = 0; c < chunks.length; c++) { all.set(chunks[c], at); at += chunks[c].length; }
    var urls = jsonUrlsOf(new TextDecoder('utf-8').decode(all));
  ```
- **Issue & Hardware Impact**:
  The blocking `onHeadersReceived` listener matches any `xmlhttprequest` URL containing broad substrings like `config`, `stream`, `media`, `metadata`, or `sources`, attaching a `StreamFilter` (`filterResponseData`) to up to 24 responses (up to 256 KB each) per page. Every matched response forces all bytes through the extension process on the parent main thread, allocates a copy per chunk (`e.data.slice(0)`), allocates a second contiguous `Uint8Array(total)`, decodes UTF-8, runs 3 global `.replace()` passes, and executes `JSON_FIND` regex scanning. Modern SPAs (e.g., AI chat SSE/JSON endpoints with `stream`, Reddit/GitHub/news APIs with `config`/`metadata`/`media`/`sources`) trigger this on non-video API traffic, adding main-thread stalls and GC churn on Cortex-A53.
- **Minimal Fix**:
  1. Reuse a single module-level `TextDecoder('utf-8')` instance instead of allocating `new TextDecoder('utf-8')` on every response.
  2. Avoid copying when `chunks.length === 1` (`chunks[0]` directly), and stop buffering once `total >= JSON_SCAN_MAX` (128 KB) since `jsonUrlsOf` slices to `JSON_SCAN_MAX` anyway (disconnecting `f` once past 128 KB isn't even needed if you just stop appending to `chunks`, cutting peak buffer size in half).
  3. Tighten or skip obviously non-video MIME types (e.g., `text/event-stream` is already excluded by `JSON_CT`, and avoid `config`/`metadata`/`sources` on non-video-bearing pages or require `d.method === 'GET'` unless host is a known player/embed frame).

---

### P2-5. `player.js` walks up to 4,000 DOM nodes + 21-selector `CHROME` query every 900 ms for the entire duration of fullscreen video
- **Severity**: P2 Medium
- **Category**: CPU/Jank & Battery
- **Files & Lines**:
  - `geckoapp/src/main/assets/kestrel-shields/player.js:195`, `326-345`
- **Verbatim Code**:
  ```javascript
  // player.js:195
  if (Date.now() - s.awayAt >= 900) putAway(s); // (a page that makes its controls late, or again)

  // player.js:329-336
  function chromeIn(root, depth, out) {
    var list = null, all = null, i, sr;
    try { list = root.querySelectorAll(CHROME); } catch (e) { list = null; }
    for (i = 0; list && i < list.length && out.length < 120; i++) out.push(list[i]);
    if (depth >= 4) return;
    try { all = root.querySelectorAll('*'); } catch (e1) { all = null; }
    for (i = 0; all && i < all.length && i < 4000; i++) { sr = VF.rootOf(all[i]); if (sr) chromeIn(sr, depth + 1, out); }
  }
  ```
- **Issue & Hardware Impact**:
  While a video is in fullscreen with Kestrel's controls active, `report()` calls `putAway(s)` every 900 ms indefinitely. Inside `putAway(s)`, `chromeIn()` runs a 21-selector `querySelectorAll(CHROME)` **and** `querySelectorAll('*')` iterating up to 4,000 elements to probe shadow roots (`VF.rootOf(all[i])`) on every single ~1 s tick. On heavy sites like YouTube (where `s.fs` is `ytd-app` or the player subtree with thousands of DOM nodes), a 2-hour video executes ~7,200 full DOM scans on the Cortex-A53 content thread, wasting CPU cycles, generating JS/DOM wrapper garbage, and draining battery.
- **Minimal Fix**:
  Keep the fast `s.gone` style re-check (lines 340–342) on the 900 ms cadence, but back off the expensive `chromeIn()` full-tree/shadow-root discovery after the first few seconds (e.g., run at 0 s, 1 s, 3 s, 8 s, then only every 15–30 s or when `repick()` swaps the video element).

---

### P2-6. `decoclips.js` schedules `setTimeout(tick, 0)` on every `scroll` event on every page and iframe, even with zero videos
- **Severity**: P2 Medium
- **Category**: CPU/Jank
- **Files & Lines**:
  - `geckoapp/src/main/assets/kestrel-shields/decoclips.js:100`, `123`
- **Verbatim Code**:
  ```javascript
  // decoclips.js:100, 123
  function soon() { if (!timer) timer = setTimeout(tick, 0); }
  ...
  try { window.addEventListener('scroll', function () { lastScroll = Date.now(); soon(); }, { passive: true, capture: true }); } catch (e2) { /* optional */ }
  ```
- **Issue & Hardware Impact**:
  `decoclips.js` is injected into every page and iframe (`all_frames: true`). Despite the file header comment (`nothing runs for a page without such clips`), the capture-phase `scroll` listener unconditionally calls `soon()`, which allocates a `setTimeout(tick, 0)` on every scroll event even when `active.length === 0 && parked.length === 0`. On every scroll frame of every webpage (including pure-text articles with zero `<video>` elements), the content main thread pays for timer creation + callback dispatch + `tick()` entry.
- **Minimal Fix**:
  Guard `soon()` (or the `scroll` and `visibilitychange` listeners):
  ```javascript
  function soon() { if (!timer && (active.length || parked.length)) timer = setTimeout(tick, 0); }
  ```

---

### P2-7. `CpuMeter.sample()` rescans `/proc` and re-opens `/proc/<pid>/cmdline` for every non-Kestrel PID every 5 s, and recompiles `Regex` per call
- **Severity**: P2 Medium
- **Category**: Efficiency / CPU
- **Files & Lines**:
  - `app/src/main/kotlin/app/kestrel/browser/diag/CpuMeter.kt:81-104`
- **Verbatim Code**:
  ```kotlin
  // CpuMeter.kt:81-83, 87-93
  internal fun short(name: String): String = name.substringAfter(':', "").let { n ->
      if (n.isEmpty()) "parent" else n.removePrefix("sandboxed_").replace(Regex("_disable_art_image_\\d*$"), "").ifEmpty { n }
  }

  private fun sample() {
      val now = SystemClock.elapsedRealtime()
      val dirs = File("/proc").list() ?: return
      val seen = HashSet<Int>()
      for (d in dirs) {
          val pid = d.toIntOrNull() ?: continue
          var p = synchronized(lock) { procs[pid] }
          if (p == null) { val n = nameOf(pid) ?: continue; p = Proc(n); synchronized(lock) { procs[pid] = p } }
  ```
- **Issue & Hardware Impact**:
  Every 5 seconds while foregrounded, `CpuMeter.sample()` lists `/proc` (~200–350 entries on Android 10) and calls `nameOf(pid)`—which opens and reads `/proc/<pid>/cmdline`—for **every** numeric PID not in `procs`. Because rejected (non-Kestrel) PIDs are never remembered, `sample()` re-attempts hundreds of `open()`/`read()`/`close()` syscalls (most failing with `EACCES` under Android 10 SELinux, allocating `FileNotFoundException` stack traces inside `readText`!) every 5 seconds on the single-threaded `Io.exec` worker. Additionally, `short()` allocates and compiles a new `Regex("_disable_art_image_\\d*$")` on every call.
- **Minimal Fix**:
  1. Cache rejected PIDs in a `HashSet<Int>` (`ignoredPids`), pruning it with `ignoredPids.retainAll(allNumericPids)` at the end of each `sample()` (so recycled PIDs are re-checked when a PID disappears and later returns).
  2. Hoist `private val ART_SUFFIX = Regex("_disable_art_image_\\d*$")` to a class-level constant.

---

## P3 Low Findings

### P3-1. Redundant `enforceLiveLimit()` + synchronous `/proc/meminfo` & `getMemoryInfo()` IPC on UI thread during tab open/switch
- **Severity**: P3 Low
- **Category**: CPU/Jank
- **Files & Lines**:
  - `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:1524-1527`, `1677`, `2055-2075`
- **Verbatim Code**:
  ```kotlin
  // BrowserActivity.kt:1524-1527 (show)
  attachContent(tab)
  tab.session?.setActive(true)
  applyPrivacyFlags()
  enforceLiveLimit()

  // BrowserActivity.kt:1677 (ensureSession, called by attachContent)
  if (cover && (state != null || pending != null)) coverRevive(tab)
  enforceLiveLimit()
  return s

  // BrowserActivity.kt:2055-2075
  private fun liveBudget(): Int {
      val am = getSystemService(ActivityManager::class.java)
      val mi = ActivityManager.MemoryInfo()
      try { am?.getMemoryInfo(mi) } catch (e: Exception) { /* keep the zeros */ }
      val avail = Health.memAvailableMb().let { if (it >= 0) it else if (mi.availMem > 0) (mi.availMem shr 20).toInt() else -1 }
      return LiveBudget.memoryLimit(avail, am?.isLowRamDevice != false, mi.lowMemory)
  }
  ```
- **Issue & Hardware Impact**:
  When switching to a hibernated or new tab, `show(tab)` calls `attachContent(tab)` -> `ensureSession(tab)` -> `enforceLiveLimit()`, and then `show(tab)` calls `enforceLiveLimit()` a **second** time immediately after. Each call invokes `liveBudget()`, which performs a synchronous `ActivityManager.getMemoryInfo()` Binder IPC + synchronous `/proc/meminfo` file read on the UI thread, and `enforceLiveLimit()` reads `/proc/meminfo` *again* per hibernated tab in the log line (line 2071).
- **Minimal Fix**:
  Remove the duplicate `enforceLiveLimit()` call from either `show()` (when `attachContent` already invoked it) or `ensureSession()`, and reuse the `avail` MB value computed in `liveBudget()` instead of calling `Health.memAvailableMb()` again per hibernated tab.

---

### P3-2. Synchronous `MediaCodecList(ALL_CODECS)` Binder IPC on main thread on every video start
- **Severity**: P3 Low
- **Category**: CPU/Jank
- **Files & Lines**:
  - `geckoapp/src/main/kotlin/app/kestrel/browser/web/InlinePlayer.kt:185-188`
  - `geckoapp/src/main/kotlin/app/kestrel/browser/NativePlayerActivity.kt:204-207`
- **Verbatim Code**:
  ```kotlin
  // InlinePlayer.kt:185-188 (and identical at NativePlayerActivity.kt:204-207)
  override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
      val hw = try { MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { it.name == decoderName }?.isHardwareAccelerated } catch (e: Throwable) { null }
      if (!priv) { NativePlayerStats.decoder = decoderName; NativePlayerStats.decoderHardware = hw }
      say("decoder", "$decoderName ${when (hw) { true -> "(hardware)"; false -> "(software)"; else -> "" }}, ready in $initializationDurationMs ms")
  }
  ```
- **Issue & Hardware Impact**:
  Instantiating `MediaCodecList(MediaCodecList.ALL_CODECS)` queries `mediaserver` over Binder and enumerates all device codecs synchronously on the main thread right at video startup—solely to log `(hardware)` vs `(software)` in diagnostics (even though `BrowserActivity` specifically added `decodersWarmRunnable` at 20 s to keep codec enumeration off hot paths).
- **Minimal Fix**:
  Cache a `Map<String, Boolean>` of `codecName -> isHardwareAccelerated` lazily in a shared helper (populated once on `Io.exec` during `decodersWarmRunnable` or on first lookup off the main thread), and do an O(1) map lookup in `onVideoDecoderInitialized`.

---

### P3-3. `ScrollBoost.kt` retries unreadable `/sys/devices/system/cpu/...` 80 times per session even when `experiment == false`
- **Severity**: P3 Low
- **Category**: Efficiency / Battery
- **Files & Lines**:
  - `geckoapp/src/main/kotlin/app/kestrel/browser/ScrollBoost.kt:102-125`
- **Verbatim Code**:
  ```kotlin
  // ScrollBoost.kt:102-112
  fun scrollStarted(experiment: Boolean, now: Long) {
      if (taken >= MAX_SAMPLES || (lastAt != 0L && now - lastAt < MIN_GAP_MS)) return
      lastAt = now; taken++
      Io.exec {
          try {
              val a = read()
              if (a == null) { unreadable++; return@exec }
              Io.main.postDelayed({ Io.exec { try { read()?.let { b -> record(experiment, a, b) } } catch (e: Throwable) { /* evidence only */ } } }, LATER_MS)
          } catch (e: Throwable) { /* evidence only */ }
      }
  }
  ```
- **Issue & Hardware Impact**:
  On Android 10 devices where SELinux blocks app reads of `/sys/devices/system/cpu/cpu*/cpufreq/scaling_cur_freq`, `ScrollBoost.scrollStarted()` still dispatches to `Io.exec` and attempts 4–6 failing sysfs reads per scroll up to `MAX_SAMPLES` (80) times per session, even when `experiment == false`.
- **Minimal Fix**:
  Bail out permanently after the first `read() == null` (e.g., `if (unreadable > 0) return` at the top of `scrollStarted()`), so SELinux-denied devices pay only 1 probe per process instead of 80.

---

## Verified Clean / Recent Fixes Not Re-Reported

- **alpha143–alpha149 fixes verified in place**: `KeepReadyService` delayed 2.5 s + `stopWithTask="false"` + self-stop in `onTaskRemoved`; `FilterUpdater` 6 h reject backoff; `Engine.start` single-start guard; `gate-main.js` skips `MutationObserver` when `lightVids.length === 0`; `content.js` `startHidCount` uses `requestIdleCallback`; `UpdateWaitActivity` + `UpdatedReceiver` (`MY_PACKAGE_REPLACED`); `.dm` baseline profile attached on low-storage update path.
- **Verified safe**: `PictureSurface.release()` calls `p.clearVideoSurface(it)` before `g.release()` (no Surface-before-player race in `InlinePlayer` or `NativePlayerActivity`). `Neon.pulse` properly detaches on `onViewDetachedFromWindow` and pauses on visibility changes (`GlowView`). `kestrel-shields/engine.js` uses zero-allocation 32-bit-limb FNV-1a + 8 KB `gramPair` prefilter + memoized `ntByDomain`—very well tuned for Cortex-A53.
- **Deliberately left alone in alpha145–147 (not re-reported)**: duplicate `vfind.js` in manifest, `guard-main.js` tap-time `playerAt()`, `pagetime.js` post-load `cadence` rAF, `SL_WAIT_MS` scriptlet wait, `KeepReadyService` uptime-clock timer, update download cap.

---

## Cross-App Observations

- **LinkMeter Fast Wi-Fi integration**: `BrowserActivity.onNetworkChanged()` (`BrowserActivity.kt:3302-3307`) cleanly adapts `GeckoEngine.applyNetwork(prefs)` (DNS/HTTP3/IPv6), `DownloadController.setPageYieldKBps()`, and `PhoneBridge.modeChanged()` when LinkMeter's VPN/fast tunnel transitions—no issues found.
- **Shared Android 10 Go / 128 MB heap pattern**: Like other apps on this tablet (`alps 711`), singleton-to-Activity callback leaks (P1-1) and single-threaded background executor head-of-line blocking (P2-2) are disproportionately painful on a 128 MB heap / quad-A53 device where processes stay alive across backgrounding (`KeepReadyService`, `DownloadService`, 2-minute `ProcessLife.maybeExit`).
- **Media3 / GeckoView 162**: Worth keeping in mind when comparing with YT Lite that Kestrel is now on GeckoView 162 (`162.0.20261204170453`) + Media3 `1.11.1` with `SurfaceView` / `GlPicture` hardware decode path.
