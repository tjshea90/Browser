# Kestrel Browser Audit — Round 2 (`alpha150` / `73fe0ead`)

- **Repository**: https://github.com/tjshea90/browser
- **Audited commit**: `73fe0ead` (`origin/claude/audit-alpha149-fixes`, release `kestrel-g-v0.3.0-alpha150`, `versionCode = 251`, extension `1.0.251`)
- **Prior baseline**: `124fe25c` (`alpha149`) — all fixed, rejected, and explicitly deferred items from `research/AUD6_VERIFICATION_2026-12-11.md` and `research/AUD7_VERIFICATION_2026-12-11.md` are excluded.
- **Target hardware**: Unrooted 32-bit Android 10 Go tablet (`alps 711`), MediaTek MT8168B (quad Cortex-A53), Mali-G52, 2 GB RAM, 128 MB heap class, 564 dp (`600x973 px` @ 170 dpi), no Google Play Services.

---

## 1. `alpha150` Diff Review (`124fe25c..73fe0ead`)

Most `alpha150` fixes landed cleanly (notably `NativePlayerActivity` ticker stop in `onPause`, `DownloadController` `kestrel-probe` lane, `background.js` `guardAnswer` waiting on `cfgWait` + `procCache` eviction + `jsonDecoder` reuse/`JSON_SCAN_MAX`, `ScrollClocks` 3-strike stop, `UpdateManager` verify catch + `installRunning`, `UpdateWaitActivity` `onStart`/`onStop` + `ID_INSTALLED = 4714`, and `GeckoPrefs` logging).

Four `alpha150` fixes have remaining gaps or regressions covered in detail below:
1. **AUD7 P1-1 (`ShieldsBridge.detach`)** clears `current` and the WebExtension message delegate, but never quits `ShieldsBridge`'s 3 native `HandlerThread`s (`F2`).
2. **AUD7 P2-6 (`decoclips.js`)** guards `soon()` on `active.length || parked.length`, but `soon()` still checks `!timer` — which is always false while any clip is governed — and `reschedule()` continues firing every 500 ms while `document.hidden` (`F3`).
3. **AUD7 P2-3 (`FilterUpdater.compile`)** drops the builder before codec serialization, but `FilterSetCodec.write()` still allocates ~3× the `.kfs` byte size and `FilterUpdater` immediately calls `FilterSetCodec.read(data)` outside the OOM catch while two `FilterSet` instances are already live (`F4`).
4. **AUD7 N9 (`VideoFlow.lookNow` / `verifyNow`)** places the closed-tab / background-app check *after* the `if (t.loading && tries < 6)` retry branch (`F6`).

---

## 2. Findings Summary

| ID | Severity | Category | Location | Summary |
| :--- | :--- | :--- | :--- | :--- |
| **F1** | P0 Critical | Bug/Race | `geckoapp/.../kestrel-shields/videoprobe.js:75` & `player.js:15` | `videoprobe.js` defines `window.KestrelVP` at `document_start`, silently disabling `player.js` on every real web page |
| **F2** | P1 High | RAM/GC | `geckoapp/.../web/ShieldsBridge.kt:112-120, 466-470` | `ShieldsBridge.detach` never calls `quitSafely()` on its 3 `HandlerThread`s, leaking 3 threads per `BrowserActivity` recreation |
| **F3** | P1 High | Bug/Race / Battery | `geckoapp/.../kestrel-shields/decoclips.js:99-100, 122-123` | `soon()` is a no-op whenever `timer` is armed, breaking immediate scroll-hold/visibility wake; `reschedule()` ticks while hidden |
| **F4** | P1 High | RAM/GC | `app/.../shield/FilterUpdater.kt:244-256` & `core/.../FilterSetCodec.kt:26-56` | 3× `FilterSet` + 3× `.kfs` byte-buffer heap spike during list updates (outside OOM catch) on a 128 MB heap |
| **F5** | P1 High | Battery / Bug/Race | `courier/.../CourierService.kt:45-48, 78` | `WakeLock` created without `setReferenceCounted(false)` is acquired every 2 s and released once, leaking CPU wake lock for up to 15 min |
| **F6** | P2 Medium | Bug/Race / Battery | `geckoapp/.../web/VideoFlow.kt:135-139, 189-193` | Closed-tab / background guard in `lookNow()` and `verifyNow()` runs *after* the 2 s retry loop |
| **F7** | P2 Medium | Bug/Race / Battery | `courier/.../CourierRuntime.kt:140-145` | Periodic tick calls `engine.tick()` but never `streams.tick()`, leaving phone-side HLS/DASH streams stuck in `WAITING_NETWORK` |
| **F8** | P2 Medium | RAM/GC | `geckoapp/.../BrowserActivity.kt:464, 1033` | `frameThread` (`HandlerThread("kestrel-frames")`) is never quit in `onDestroy()` |
| **F9** | P2 Medium | CPU/Jank | `app/.../diag/LiveDiag.kt:198-203, 322-357` | `LiveDiag.request()` runs `Health.report()`, `facts()`, `weekView()`, and `Advisor.advise()` on UI thread; `HttpURLConnection` never disconnects |
| **F10** | P3 Low | CPU/Jank / Battery | `geckoapp/.../kestrel-shields/content.js:159-162, 201-208` | `startProcedural()` observes `characterData: true` without `document.hidden` check; `startHidCount()` deduplicates `sent` with truncated keys |

---

## 3. Detailed Findings

### F1 — `videoprobe.js` clobbers `window.KestrelVP` at `document_start`, silently disabling `player.js` on all real pages
- **Severity**: `P0 Critical`
- **Category**: `Bug/Race`
- **Locations**:
  - `geckoapp/src/main/assets/kestrel-shields/manifest.json:237-246` and `310-316`
  - `geckoapp/src/main/assets/kestrel-shields/videoprobe.js:75`
  - `geckoapp/src/main/assets/kestrel-shields/player.js:15`
  - `geckoapp/src/main/assets/kestrel-shields/videobar.js:145`

**Verbatim code (`73fe0ead`)**:
```json
// geckoapp/src/main/assets/kestrel-shields/manifest.json:310-315
      "js": [
        "videoprobe.js"
      ],
      "run_at": "document_start",
      "all_frames": true,
```
```js
// geckoapp/src/main/assets/kestrel-shields/videoprobe.js:75
    window.KestrelVP = { seen: function () { return seen.slice(); }, stalls: function () { return reported.slice(); } };      // for the tests
```
```js
// geckoapp/src/main/assets/kestrel-shields/player.js:15
window.KestrelVP = window.KestrelVP || (function () {
```
```js
// geckoapp/src/main/assets/kestrel-shields/videobar.js:145
    function kpOwns() { try { return !!(window.KestrelVP && window.KestrelVP.active && window.KestrelVP.active()); } catch (e) { return false; } }
```

**Impact**:
`videoprobe.js` runs unconditionally at `document_start` on every `http://` and `https://` page/frame and assigns `window.KestrelVP = { seen, stalls }`. When `player.js` loads later at `document_idle` in the same content-script sandbox, `window.KestrelVP || (function () { ... })()` short-circuits and **never executes the `player.js` IIFE**. As a result, Kestrel's entire full-screen video controls driver (`fullscreenchange` hook, `vst`/`vtap` messaging, `putAway` chrome hiding, `object-fit: contain`, quality reporting) is completely dead on real web pages, and `videobar.js`'s `kpOwns()` always evaluates to `false`. Existing Playwright tests missed this because `web-tests/player.test.js` injects only `player.js` and `web-tests/videoprobe.test.js` injects only `videoprobe.js`.

**Minimal fix sketch**:
1. Rename the test export in `geckoapp/src/main/assets/kestrel-shields/videoprobe.js:75` from `window.KestrelVP` to `window.KestrelVProbe`.
2. Update `web-tests/videoprobe.test.js:86` (and any other assertions in that test) to check `window.KestrelVProbe`.
3. Add a regression test in `web-tests/player.test.js` that loads `videoprobe.js` before `player.js` and asserts `typeof window.KestrelVP.active === 'function'`.

---

### F2 — `ShieldsBridge` leaks 3 native `HandlerThread`s on every `BrowserActivity` recreation
- **Severity**: `P1 High`
- **Category**: `RAM/GC` / `Bug/Race`
- **Location**: `geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt:112-120` and `466-470`

**Verbatim code (`73fe0ead`)**:
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt:112-120
    private val workerThread = android.os.HandlerThread("kestrel-shield", android.os.Process.THREAD_PRIORITY_DEFAULT).also { it.start() }
    private val workerHandler = android.os.Handler(workerThread.looper)
    private val cosmeticThread = android.os.HandlerThread("kestrel-cosmetic", android.os.Process.THREAD_PRIORITY_DEFAULT).also { it.start() }
    private val cosmeticHandler = android.os.Handler(cosmeticThread.looper)
    private val imageThread = android.os.HandlerThread("kestrel-image", android.os.Process.THREAD_PRIORITY_DEFAULT).also { it.start() }
    private val imageHandler = android.os.Handler(imageThread.looper)
```
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/web/ShieldsBridge.kt:466-470
        fun detach(bridge: ShieldsBridge) {
            if (current !== bridge) return
            current = null
            try { installedExt?.setMessageDelegate(null, "kestrel") } catch (e: Throwable) { Log.w(Io.TAG, "Kestrel Shields: could not let go of the message delegate", e) }
        }
```

**Impact**:
AUD7 P1-1 added `ShieldsBridge.detach(it)` in `BrowserActivity.onDestroy()`, which clears `current` and the extension delegate, but never stops `workerThread`, `cosmeticThread`, or `imageThread`. Every activity recreation (configuration change, split-screen, or finish + relaunch in the same process) permanently leaks 3 live native threads (~1 MB virtual stack each on 32-bit Android 10 Go, where 32-bit virtual address space and 2 GB RAM are tight) and retains the old `ShieldsBridge` instance and its captured `BrowserActivity` lambdas as GC roots via the live `Looper` threads.

**Minimal fix sketch**:
Add a `shutdown()` method on `ShieldsBridge` and invoke it unconditionally at the start of `detach(bridge)` (even if a newer activity already replaced `current`):
```kotlin
fun shutdown() {
    workerThread.quitSafely()
    cosmeticThread.quitSafely()
    imageThread.quitSafely()
}

fun detach(bridge: ShieldsBridge) {
    bridge.shutdown()
    if (current !== bridge) return
    current = null
    try { installedExt?.setMessageDelegate(null, "kestrel") } catch (e: Throwable) { Log.w(Io.TAG, "Kestrel Shields: could not let go of the message delegate", e) }
}
```
(Alternatively, hoist the 3 `HandlerThread`s to `companion object` singletons so recreation allocates zero new threads.)

---

### F3 — `decoclips.js` `soon()` is a no-op whenever `timer` is armed, and `reschedule()` ticks forever while hidden
- **Severity**: `P1 High`
- **Category**: `Bug/Race` / `CPU/Jank` / `Battery`
- **Location**: `geckoapp/src/main/assets/kestrel-shields/decoclips.js:99-100` and `122-123`

**Verbatim code (`73fe0ead`)**:
```js
// geckoapp/src/main/assets/kestrel-shields/decoclips.js:99-100
    function reschedule() { if (active.length || parked.length) timer = setTimeout(tick, T.tick); }
    function soon() { if (!timer && (active.length || parked.length)) timer = setTimeout(tick, 0); } // AUD7 (P2-6): a scroll on a page with no governed clip costs nothing (tick has nothing to do then)
```
```js
// geckoapp/src/main/assets/kestrel-shields/decoclips.js:122-123
    try { document.addEventListener('visibilitychange', soon, false); } catch (e1) { /* optional */ }
    try { window.addEventListener('scroll', function () { lastScroll = Date.now(); soon(); }, { passive: true, capture: true }); } catch (e2) { /* optional */ }
```

**Impact**:
1. **Scroll-hold & visibility wake are delayed up to 500 ms**: Whenever any clip is in `active` or `parked`, `tick()` ends by calling `reschedule()`, which sets `timer = setTimeout(tick, T.tick)` (500 ms). Because `timer` is always non-zero while governed clips exist, `soon()`'s `if (!timer && ...)` guard is **always false**. Thus, starting a scroll on MT8168B fails to immediately pause decorative autoplay videos (they keep decoding/compositing on Cortex-A53 + Mali-G52 for up to 500 ms into the scroll), and returning to a visible tab waits up to 500 ms before resuming.
2. **Background timer drain**: While `document.hidden === true`, `tick()` parks all `active` clips into `parked`, then `reschedule()` sees `parked.length > 0` and keeps firing a 500 ms `setTimeout` indefinitely in every backgrounded tab that had a decorative clip, waking the Gecko content process twice per second for zero work.

**Minimal fix sketch**:
Track a `fast` flag so `soon()` preempts the 500 ms timer at most once per turn, and stop `reschedule()` when the document is hidden and nothing remains active:
```js
var fast = false;
function reschedule() {
  if (document.hidden && !active.length) return;
  if (active.length || parked.length) timer = setTimeout(tick, T.tick);
}
function soon() {
  if (fast || !(active.length || parked.length)) return;
  if (timer) { clearTimeout(timer); timer = 0; }
  fast = true;
  timer = setTimeout(tick, 0);
}
// At the top of tick():
timer = 0; fast = false;
```

---

### F4 — `FilterUpdater` + `FilterSetCodec` create a 3× `FilterSet` + 3× `.kfs` byte-buffer peak heap spike on a 128 MB heap
- **Severity**: `P1 High`
- **Category**: `RAM/GC`
- **Locations**:
  - `app/src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt:244-256`
  - `core/src/main/kotlin/app/kestrel/core/filter/FilterSetCodec.kt:26-56` and `145-157`

**Verbatim code (`73fe0ead`)**:
```kotlin
// app/src/main/kotlin/app/kestrel/browser/shield/FilterUpdater.kt:244-256
        val (fs, scriptlets) = try { compile(srcDir, sources) } catch (oom: OutOfMemoryError) {
            return Result.Failed("Not enough memory to build the lists; kept the current ones")
        }
        val active = Engine.peek() ?: Engine.awaitLoaded(ctx, 60_000L)
        ...
        val data = FilterSetCodec.write(fs)
        FilterSetCodec.read(data) // must round-trip, or it never ships
        val tmp = File(dir, "current.kfs.tmp")
        tmp.writeBytes(data)
```
```kotlin
// core/src/main/kotlin/app/kestrel/core/filter/FilterSetCodec.kt:26, 52-56, 145-157
        val bos = ByteArrayOutputStream(1 shl 20)
        ...
        val body = bos.toByteArray()
        val crc = CRC32().also { it.update(body, 0, body.size) }.value
        val out = ByteBuffer.allocate(body.size + 8)
        out.put(body); out.putLong(crc)
        return out.array()
    ...
    private fun longs(d: DataOutputStream, a: LongArray) {
        d.writeInt(a.size)
        val bb = ByteBuffer.allocate(a.size * 8)
        bb.asLongBuffer().put(a)
        d.write(bb.array())
    }
```

**Impact**:
AUD7 P2-3 freed the builder before serialization, but right after `compile()` finishes:
1. Both `active` (in `Engine`) and `fs` (newly compiled) are live simultaneously.
2. `FilterSetCodec.write(fs)` holds `bos`'s internal buffer + `bos.toByteArray()` (`body`) + `ByteBuffer.allocate(body.size + 8)` (`out`) — **3× the serialized `.kfs` size** on the Java heap at once, plus temporary full-array `ByteBuffer` copies in `longs()`/`ints()`.
3. `FilterSetCodec.read(data)` (line 254, *outside* the `OutOfMemoryError` catch) then allocates a **third full `FilterSet`** while `active`, `fs`, and `data` are all still referenced, only to immediately discard the parsed copy.
On a 32-bit Android 10 Go tablet with a 128 MB heap class (~210k EasyList/EasyPrivacy/OISD rules), this creates a massive GC stall or uncaught `OutOfMemoryError` during background filter updates.

**Minimal fix sketch**:
1. Add a streaming `FilterSetCodec.writeTo(fs: FilterSet, out: OutputStream)` using `CheckedOutputStream(BufferedOutputStream(out, 16384), CRC32())` and a single reusable 16 KB `ByteBuffer` for chunked `longs()`/`ints()` writes, appending the 8-byte CRC at the end (eliminating all 3 full `.kfs` byte-array copies).
2. In `FilterUpdater.kt`, wrap the write + verify step in `catch (oom: OutOfMemoryError)`, stream `fs` directly to `tmp`, null out `fs` (`var fs: FilterSet? = ...; FilterSetCodec.writeTo(fs!!, tmp); fs = null`), and then run the round-trip verification reading from `tmp` (or keep the verified `FilterSet` to pass directly to `Engine.swap(...)` so it isn't parsed twice).

---

### F5 — `CourierService` leaks its partial `WakeLock` for up to 15 minutes after downloads/tunnels finish
- **Severity**: `P1 High`
- **Category**: `Battery` / `Bug/Race`
- **Location**: `courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:45-48` and `78`

**Verbatim code (`73fe0ead`)**:
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:45-48
            if (busy && wake?.isHeld != true) {
                wake = (getSystemService(PowerManager::class.java)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kestrelcourier:downloading").also { it.acquire(15 * 60_000L) }
            } else if (!busy) { wake?.let { if (it.isHeld) it.release() }; wake = null }
            else if (busy) { wake?.acquire(15 * 60_000L) }                 // renewed while the download goes on
```
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:78
        wake?.let { if (it.isHeld) it.release() }
```

**Impact**:
Android `PowerManager.WakeLock` defaults to `isReferenceCounted = true` (unlike `DownloadService.kt:113` and `WifiBoost.kt:27`, which explicitly set `setReferenceCounted(false)`). While `busy` is true, `refresh` runs every 2 seconds and calls `wake?.acquire(15 * 60_000L)`, incrementing the internal acquire count on every tick. When `busy` flips to `false` (or in `onDestroy()`), `it.release()` is called **only once**, leaving the reference count > 0 and dropping the `wake` handle (`wake = null`). PowerManager keeps the phone's CPU awake for the full remaining 15-minute timeout after every download or proxied page load, draining battery.

**Minimal fix sketch**:
Call `setReferenceCounted(false)` when creating the `WakeLock` (matching `DownloadService.kt:113`):
```kotlin
wake = (getSystemService(PowerManager::class.java))
    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kestrelcourier:downloading")
    .apply { setReferenceCounted(false); acquire(15 * 60_000L) }
```

---

### F6 — `VideoFlow.lookNow()` and `verifyNow()` run the AUD7 N9 closed-tab/background guard *after* the retry loop
- **Severity**: `P2 Medium`
- **Category**: `Bug/Race` / `Battery`
- **Location**: `geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt:135-139` and `189-193`

**Verbatim code (`73fe0ead`)**:
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt:135-139
    private fun lookNow(t: Tab, tries: Int) {
        if (t.loading && tries < 6) { Io.main.postDelayed({ lookNow(t, tries + 1) }, 2_000); return }
        lookPending.remove(t.id)
        if (t.isNewTab || t.loading) return
        if (t.session == null || !app.kestrel.browser.ProcessLife.uiVisible) return   // AUD7 N9: a tab that was closed, or an app that went to the background, asks nothing over the network
```
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/web/VideoFlow.kt:189-193
    private fun verifyNow(t: Tab, tries: Int) {
        if (t.loading && tries < 6) { Io.main.postDelayed({ verifyNow(t, tries + 1) }, 2_000); return }
        verifyPending.remove(t.id)
        if (t.isNewTab || t.loading) return
        if (t.session == null || !app.kestrel.browser.ProcessLife.uiVisible) return   // AUD7 N9: a tab that was closed, or an app that went to the background, asks nothing over the network
```

**Impact**:
If a tab is closed while still loading (`t.loading == true`, `t.session == null`), or if the user backgrounds the app while a page is loading (`ProcessLife.uiVisible == false`), `lookNow()` and `verifyNow()` hit line 136 / 190 first and re-post themselves every 2 seconds for up to 12 seconds (`tries < 6`), retaining a strong reference to the closed `Tab` and waking the main `Looper` in the background.

**Minimal fix sketch**:
Check `t.session == null || !ProcessLife.uiVisible` *before* the `t.loading && tries < 6` retry branch, cleaning up `lookPending` / `verifyPending`:
```kotlin
if (t.session == null || !app.kestrel.browser.ProcessLife.uiVisible) {
    lookPending.remove(t.id) // verifyPending.remove(t.id) in verifyNow
    return
}
if (t.loading && tries < 6) { Io.main.postDelayed({ lookNow(t, tries + 1) }, 2_000); return }
```

---

### F7 — `CourierRuntime` periodic tick never calls `streams.tick()`, stranding phone-side HLS/DASH streams after outages
- **Severity**: `P2 Medium`
- **Category**: `Bug/Race` / `Battery`
- **Location**: `courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:138-146`

**Verbatim code (`73fe0ead`)**:
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:138-146
        val tick = object : Runnable {
            var n = 0
            override fun run() {
                if (running !== r) return
                engine.tick()
                if (++n % 60 == 0) host.tick()
                handler.postDelayed(this, if (host.needsService()) 1000L else 5000L)        // nothing running: wake rarely (battery)
            }
        }
```

**Impact**:
`DownloadController.kt:435` calls both `engine?.tick()` and `streams?.tick()`, whereas `CourierRuntime.kt:142` calls only `engine.tick()`. `StreamEngine.doTick()` (`core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt:483-495`) is the sole mechanism that retries a stream download waiting out a transport outage (`DlState.WAITING_NETWORK` with `resumeAt > 0`) or transitions it to `FAILED (STALLED)` after `outageGiveUpMs`. Without `streams.tick()`, any phone-side HLS/DASH stream that hits a transient server/network outage stays stuck in `WAITING_NETWORK` indefinitely (keeping `host.needsService() == true`, the 1 s tick loop, and the foreground WakeLock active until a full network drop/reconnect triggers `onNetwork()`).

**Minimal fix sketch**:
Add `streams.tick()` right next to `engine.tick()` on line 142 of `CourierRuntime.kt`:
```kotlin
engine.tick()
streams.tick()
```

---

### F8 — `BrowserActivity.frameThread` (`HandlerThread("kestrel-frames")`) is never quit in `onDestroy()`
- **Severity**: `P2 Medium`
- **Category**: `RAM/GC` / `Bug/Race`
- **Location**: `geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:464` and `1033`

**Verbatim code (`73fe0ead`)**:
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:464
    private val frameThread by lazy { android.os.HandlerThread("kestrel-frames").also { it.start() } }
```
```kotlin
// geckoapp/src/main/kotlin/app/kestrel/browser/BrowserActivity.kt:1033
        turnSettler.abandon(); releaseGeckoHold("closing"); stopFrameWatch(); Io.main.removeCallbacks(turnAwaitTimeout); ...
```

**Impact**:
Once a screen rotation triggers `startFrameWatch()`, `frameThread` starts and lives forever — `stopFrameWatch()` only removes the `OnFrameMetricsAvailableListener`, and `onDestroy()` never calls `frameThread.quitSafely()`. Each recreated `BrowserActivity` that rotates leaks another native `HandlerThread` + `Looper` (contrast with `Health.kt:166`, which properly quits its `HandlerThread`).

**Minimal fix sketch**:
Replace `by lazy` with a nullable `private var frameThread: android.os.HandlerThread? = null`, initialize it lazily in `startFrameWatch()`, and quit it in `onDestroy()`:
```kotlin
frameThread?.quitSafely()
frameThread = null
```

---

### F9 — `LiveDiag.request()` performs disk/system I/O on the UI thread during active browsing and leaks `HttpURLConnection`s
- **Severity**: `P2 Medium`
- **Category**: `CPU/Jank` / `Efficiency`
- **Location**: `app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:198-203`, `322-333`, and `345-357`

**Verbatim code (`73fe0ead`)**:
```kotlin
// app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:198-203
        try {
            val text = try { snapshotOnMain() } catch (e: Throwable) { "" }       // built on the UI thread by the caller
            val extras = Extras(settingsMap(), facts() + ("manualSend" to (if (manual) 1L else 0L)), stats.kindCounts(), stats.sites())
            val week = weekView()
            val advice = Advisor.advise(extras.settings, week.kindCounts(), week.sites(), extras.device).mapNotNull { DiagScrub.line(it.text()) }
            Io.exec { try { upload(text, extras, advice, now, manual, done) } finally { uploading.set(false) } }
        } catch (e: Throwable) { uploading.set(false); done?.invoke("Could not start the send.") }
```
```kotlin
// app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:322-333
    private fun repoState(token: String): RepoState = try {
        val c = URL("https://api.github.com/repos/$REPO").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 20_000; headers(c, token)
        val code = c.responseCode
        val body = if (code == 200) c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } else ""
        ...
    } catch (e: Exception) { RepoState.ERROR }
```

**Impact**:
1. **UI-thread jank during active browsing**: `LiveDiag.onFront()` schedules `request()` 2 minutes after foregrounding, so it fires while the user is actively reading or scrolling. On the UI thread, `snapshotOnMain()` invokes `Health.report()` (which reads `/proc/meminfo` twice, queries `PackageManager` + `ActivityManager.runningAppProcesses`, and reads disk files in `CrashNote`/`LastRun`), followed by `facts()`, `weekView()`, and `Advisor.advise()`. On Cortex-A53 with eMMC flash, this causes a noticeable multi-frame hitch.
2. **Unclosed `HttpURLConnection` sockets**: Neither `repoState()` (which also skips closing `errorStream` on non-200) nor `put()` calls `c.disconnect()` in a `finally` block.

**Minimal fix sketch**:
1. Capture only UI-thread-bound engine/activity fields on the main thread, then move `Health.report()`, `settingsMap()`, `facts()`, `weekView()`, and `Advisor.advise()` inside `Io.exec { ... }`.
2. Wrap `HttpURLConnection` in `repoState()` and `put()` with `try { ... } finally { c.disconnect() }` and close `c.errorStream` when `code != 200`.

---

### F10 — `content.js`: `startProcedural()` observes `characterData: true` while hidden; `startHidCount()` deduplicates with truncated keys
- **Severity**: `P3 Low`
- **Category**: `CPU/Jank` / `Battery` / `Bug/Race`
- **Location**: `geckoapp/src/main/assets/kestrel-shields/content.js:159-162` and `201-208`

**Verbatim code (`73fe0ead`)**:
```js
// geckoapp/src/main/assets/kestrel-shields/content.js:159-162
        if (window.MutationObserver) {
          var mo = new MutationObserver(function () { if (runs >= 40 || spent > 1500) { mo.disconnect(); return; } later(); });
          mo.observe(document, { childList: true, subtree: true, characterData: true });
        }
```
```js
// geckoapp/src/main/assets/kestrel-shields/content.js:201-208
            if (!sel || sel.length > 200 || sent[sel]) continue;
            var c = 0;
            try { c = document.querySelectorAll(sel).length; } catch (e) { c = 0; }
            if (c > 0) hit.push([sel.slice(0, 90), Math.min(c, 99999), /display\s*:\s*none/i.test(m[2]) ? 1 : 0]);
            if (t0 && performance.now() - t0 > budget) break;
          }
          if (!hit.length) return;
          for (var i = 0; i < hit.length; i++) sent[hit[i][0]] = 1;
```

**Impact**:
1. In `startProcedural()`, `MutationObserver` fires on every text-node update (`characterData: true`, e.g., video timecodes, live clocks, counters) and runs `run()` even when `document.hidden === true`, burning procedural-selector budget in background tabs on Cortex-A53.
2. In `startHidCount()`, line 201 checks `sent[sel]` (full selector up to 200 chars), while line 208 records `sent[hit[i][0]] = 1` where `hit[i][0]` is `sel.slice(0, 90)`. Any matching selector longer than 90 characters is never recognized as already sent, so the second pass at 12 s re-queries and double-reports it.

**Minimal fix sketch**:
1. In `startProcedural()`'s `later()` / `run()`, bail early if `document.hidden` (and optionally trigger `later()` on `visibilitychange` when becoming visible).
2. In `startHidCount()`, check `sent[sel.slice(0, 90)]` on line 201 (or store `sent[sel] = 1` directly when pushing to `hit`).
