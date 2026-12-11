# Kestrel Browser — Round 3 Read-Only Code & Feature Audit

- **Repository:** `https://github.com/tjshea90/browser`
- **Audited Revision:** `origin/claude/admiring-bardeen-ykeskw` @ `13ed18f0` (`kestrel-g-v0.3.0-alpha151` / code `252`, `kestrel-courier-v0.1.0-alpha4` / code `4`)
- **Prior Baseline:** `alpha150` @ `73fe0ead` (cross-checked against `research/AUD8_VERIFICATION_2026-12-11.md` and `git diff 73fe0ead..13ed18f0`)
- **Target Hardware:**
  - **Tablet:** Unrooted 32-bit Android 10 Go (`alps 711`), MediaTek MT8168B (quad Cortex-A53), Mali-G52, 2 GB RAM, 128 MB Java heap class, 564 dp portrait / ~915 dp landscape (`600×973 px @ 170 dpi`), no Google Play Services.
  - **Phone Peer (Courier):** Samsung Galaxy A15 5G (Android 16).
- **Scope:** Strictly read-only audit of active modules (`geckoapp`, `app`, `shared-android`, `core`, `courier`, `geckoapp/src/main/assets/kestrel-shields/`), including regression review of the `73fe0ead..13ed18f0` diff. Zero items already fixed, rejected, or deferred in `research/AUD8_VERIFICATION_2026-12-11.md` are re-reported.

---

## 1. Verification of `alpha151` + `Courier alpha4` (`73fe0ead..13ed18f0`)

All 17 AUD8 fixes landed cleanly (`F1`–`F10`, `A1` stage 1, `A3`, `A4c`, `A5`, `A7`, `A8`, `A11`, `A13`):
- `LiveDiag` two-phase snapshot (`F9`) properly captures `DiagStats` under `@Synchronized` and disconnects `HttpURLConnection`; `SettingsView.kt:490` wraps the `sendNow` callback in `Io.main.post { ... }`. However, **blocking GitHub HTTPS I/O still runs on the single-threaded `Io.exec` lane** (`R3-03`).
- `CourierService` non-reference-counted wake lock (`F5`) fixes the stuck-lock leak, but the 2-second UI loop still runs unconditionally when idle and still issues a PowerManager Binder `acquire()` every 2 seconds while busy (`R3-06`), and idle HTTP/2 tunnels in `ConnectProxy` still hold `busy() == true` for up to 10 minutes (`R3-04`).
- `background.js` `hostEpoch`/`freshHost()` (`A4c`) prevents stale top-frame CSS answers from repopulating `cssCache`, but omits the same-host iframe key `'f|' + h` (`R3-12`).

---

## 2. Findings Summary

| ID | Severity | Category | Location | Summary |
|---|---|---|---|---|
| **R3-01** | **P1 High** | Bug/Race, CPU/Jank | `app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt:79-87`<br>`app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt:139,156-183`<br>`app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt:263` | `Neon.pulse()` removes `Pulser` on detach and never re-adds on re-attach; every portrait↔landscape rotation on `alps 711` permanently kills pill glow and leaks `LAYER_TYPE_HARDWARE` |
| **R3-02** | **P1 High** | CPU/Jank, Battery | `geckoapp/src/main/assets/kestrel-shields/player.js:195,326-358` | Fullscreen video runs `querySelectorAll('*')` (up to 4,000 nodes + 4 shadow DOM levels) and 21-selector `CHROME` query every 900 ms for the entire video |
| **R3-03** | **P1 High** | Bug/Race, CPU/Jank | `app/src/main/kotlin/app/kestrel/browser/Io.kt:17-20`<br>`app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:207-262,311,337,362` | Blocking GitHub HTTPS uploads (15–60 s timeouts + multi-MB profile PUTs) run on single-threaded `Io.exec`, starving tab-state, SQLite, thumbnail, and shield I/O |
| **R3-04** | **P1 High** | Battery, RAM/GC | `core/src/main/kotlin/app/kestrel/core/courier/ConnectProxy.kt:48,142-162`<br>`courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:60` | Idle HTTP/2 keep-alive tunnels pin Galaxy A15 5G `PARTIAL_WAKE_LOCK` for up to 10 min after browsing stops; `relay()` spawns unpooled `proxy-down` threads |
| **R3-05** | **P1 High** | Bug/Race | `courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:153-163` | `restart()` races old `pauseAllSystem()` disk checkpoints against new `Engine`/`StreamEngine` `restore()` on the same files |
| **R3-06** | **P2 Medium** | Battery, CPU/Jank | `courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:40-52` | Unconditional 2 s UI-thread polling loop while idle (1,800 wakeups/hr) + redundant 2 s `PowerManager` Binder `acquire()` calls while busy |
| **R3-07** | **P2 Medium** | RAM/GC, Bug/Race | `shared-android/kotlin/app/kestrel/platform/Remuxer.kt:60,140,221-222,292-293` | Multi-megabyte Java-heap `ByteBuffer.allocate(4–8 MiB)` allocations (up to 12 MiB in `merge`) on a 128 MB ART heap |
| **R3-08** | **P2 Medium** | Bug/Race | `core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt:374-427`<br>`core/src/main/kotlin/app/kestrel/core/download/Model.kt:224-242`<br>`app/src/main/kotlin/app/kestrel/browser/download/MediaStoreSinks.kt:84-136` | `StreamEngine.convertFinished()` ("Make MP4") leaks reopened `src` `Sink` (`ParcelFileDescriptor` / `RandomAccessFile`) and leaves FD open during `swap()`/`delete()` |
| **R3-09** | **P2 Medium** | Efficiency | `app/src/main/kotlin/app/kestrel/browser/download/SqliteStore.kt:56-58` | N+1 SQLite queries on download store startup (`SELECT ... FROM segments WHERE dl=?` per download row) |
| **R3-10** | **P2 Medium** | RAM/GC, CPU/Jank | `app/src/main/kotlin/app/kestrel/browser/ui/Panels.kt:61,125,220-239` | `TabSwitcher`, `ListPanel`, and `SuggestionList` `BaseAdapter.getView()` ignore `convertView`, inflating fresh layouts and `RippleDrawable`s on every bind/keystroke |
| **R3-11** | **P2 Medium** | RAM/GC, Bug/Race | `app/src/main/kotlin/app/kestrel/browser/ui/ThumbStore.kt:24-27,48-51,80-82` | Double bitmap allocation in `scaleTo()`, non-atomic `.webp`/`.page` overwrites, and off-by-one extra eviction in `trim()` when `keep?.thumb == null` |
| **R3-12** | **P3 Low** | Bug/Race | `geckoapp/src/main/assets/kestrel-shields/background.js:730,765,768` | AUD8 A4 edge case: `freshHost()` / `main_frame` navigation only evicts `'t|' + h`, leaving same-host iframe `'f|' + h` CSS cached/in-flight for up to 60 s |
| **R3-13** | **P3 Low** | RAM/GC | `geckoapp/src/main/assets/kestrel-shields/youtube.js:49-58` | `attach()` leaks `durationchange` capture listener on old `player` element when YouTube replaces the player DOM node |

---

## 3. Detailed Findings

### P1 High

#### R3-01 — `Neon.pulse()` permanently breaks pill glow and leaks `LAYER_TYPE_HARDWARE` after portrait↔landscape rotation
- **Severity:** `P1 High` | **Category:** `Bug/Race`, `CPU/Jank`
- **Location:**
  - `app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt:79-87`
  - `app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt:139,156-183`
  - `app/src/main/kotlin/app/kestrel/browser/ui/TabGrid.kt:263`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// app/src/main/kotlin/app/kestrel/browser/ui/Neon.kt:79-87
    fun pulse(v: GlowView, lo: Float = 0.5f, hi: Float = 1f, periodMs: Long = 4200L) {
        val p = Pulser(v, lo, hi, periodMs)
        pulsers.add(p)
        v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { apply(p, view.isShown) }
            override fun onViewDetachedFromWindow(view: View) { stop(p); pulsers.remove(p) }
        })
        if (v.isAttachedToWindow) apply(p, v.isShown)
    }
```
```kotlin
// app/src/main/kotlin/app/kestrel/browser/ui/BottomDock.kt:139, 156-160, 179-182
        Neon.pulse(pillGlow, 0.3f, 1f, 3400L)
...
    private fun layoutFor(wideNow: Boolean) {
        wide = wideNow
        urlRow.removeAllViews(); actionRow.removeAllViews()
        // children are re-parented below; remove from any previous parent first
        for (v in listOf<View>(back, forward, home, newTab, tabs, download, menu, pillHolder, spacer, urlRow, actionRow)) (v.parent as? android.view.ViewGroup)?.removeView(v)
...
    override fun onMeasure(w: Int, h: Int) {
        val wideNow = MeasureSpec.getSize(w) >= context.dp(WIDE_DP)
        if (wideNow != wide) layoutFor(wideNow)
        super.onMeasure(w, h)
    }
```
- **Hardware Impact (`alps 711` / Mali-G52 / 2 GB RAM):** `alps 711` is 564 dp in portrait and ~915 dp in landscape, while `BottomDock.WIDE_DP = 760`. Every single portrait↔landscape rotation calls `layoutFor(wideNow)` which detaches and re-parents `pillHolder` (containing `pillGlow`). On detach, `onViewDetachedFromWindow` calls `pulsers.remove(p)`. On immediate re-attach, `onViewAttachedToWindow` calls `apply(p, view.isShown)` **without re-adding `p` to `pulsers`**. Inside `apply(p, true)` → `start(p)`, `p.view.setLayerType(LAYER_TYPE_HARDWARE, null)` is set and `p.running = true`, but because `p` is no longer in `pulsers`:
  1. `ticker` never animates `pillGlow` again for the rest of the process lifetime.
  2. `applyAll()` (called on `away(true)`, `busy(true)`, `touching(true)`, `covered(true)`, or `Neon.mode = OFF`) never sees `p`, so `pillGlow` retains a Mali-G52 hardware layer texture in GPU memory even when the app is backgrounded, covered by settings/downloads, or Neon is turned off.
  3. Secondary minor leak: `TabGrid.kt:263` calls `Neon.pulse(glow, ...)` before `wrap` is attached; if a card view is built and never attached, `p` stays in `pulsers` forever.
- **Minimal Fix Sketch:**
  In `Neon.kt:79-87`, only hold `p` in `pulsers` while attached:
  ```kotlin
  fun pulse(v: GlowView, lo: Float = 0.5f, hi: Float = 1f, periodMs: Long = 4200L) {
      val p = Pulser(v, lo, hi, periodMs)
      v.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
          override fun onViewAttachedToWindow(view: View) {
              if (!pulsers.contains(p)) pulsers.add(p)
              apply(p, view.isShown)
          }
          override fun onViewDetachedFromWindow(view: View) {
              stop(p); pulsers.remove(p)
          }
      })
      if (v.isAttachedToWindow) { pulsers.add(p); apply(p, v.isShown) }
  }
  ```

---

#### R3-02 — `player.js` runs full-subtree `querySelectorAll('*')` + shadow DOM traversal every 900 ms for the entire fullscreen video
- **Severity:** `P1 High` | **Category:** `CPU/Jank`, `Battery`
- **Location:** `geckoapp/src/main/assets/kestrel-shields/player.js:195,326-358`
- **Verbatim Code (`13ed18f0`):**
```javascript
// geckoapp/src/main/assets/kestrel-shields/player.js:195
      if (Date.now() - s.awayAt >= 900) putAway(s);                           // (a page that makes its controls late, or again)
```
```javascript
// geckoapp/src/main/assets/kestrel-shields/player.js:329-348
    function chromeIn(root, depth, out) {                // the page's control elements inside [root], also inside the shadow trees below it (open or closed: Firefox gives a content script both)
      var list = null, all = null, i, sr;
      try { list = root.querySelectorAll(CHROME); } catch (e) { list = null; }
      for (i = 0; list && i < list.length && out.length < 120; i++) out.push(list[i]);
      if (depth >= 4) return;
      try { all = root.querySelectorAll('*'); } catch (e1) { all = null; }
      for (i = 0; all && i < all.length && i < 4000; i++) { sr = VF.rootOf(all[i]); if (sr) chromeIn(sr, depth + 1, out); }
    }
    function putAway(s) {
      s.awayAt = Date.now();
      ...
      if (own) chromeIn(own, 1, found);
      chromeIn(s.fs, 0, found);
      ...
      if (rn && rn !== document && rn.querySelectorAll) chromeIn(rn, 1, found);
```
- **Hardware Impact (MT8168B Cortex-A53 / Battery):** During fullscreen playback (the most latency- and battery-sensitive workload on the tablet), `putAway(s)` executes every ~900 ms indefinitely. Each call runs `querySelectorAll(CHROME)` (21 class selectors) **and** `querySelectorAll('*')` (iterating up to 4,000 DOM elements and recursing up to 4 shadow-root levels) across up to three roots (`own`, `s.fs`, `rn`). On complex SPA players (YouTube, Yahoo Finance, JW/Shaka), this creates a recurring main-thread JS spike + NodeList garbage every second for a 30–60 minute video, directly competing with GeckoView's compositor and video decode on quad Cortex-A53 cores.
- **Minimal Fix Sketch:**
  Split `putAway(s)` into:
  1. **Cheap fast-path on tick (every 900 ms):** only re-check `s.v.controls` and the already-captured `s.gone` array (typically 2–6 elements) to re-assert `display: none !important`.
  2. **Full `chromeIn()` scan only when needed:** run on fullscreen enter (`s.scans = 0`), a few short settle checks (e.g., at 1 s and 3 s), and whenever a lightweight `MutationObserver` on `s.fs` (`{ childList: true, subtree: true }`, debounced to ≥500 ms and disconnected in `bringBack`) sees new nodes added.

---

#### R3-03 — `LiveDiag` runs blocking GitHub HTTPS uploads (15–60 s timeouts) on single-threaded `Io.exec`, starving all local browser I/O
- **Severity:** `P1 High` | **Category:** `Bug/Race`, `CPU/Jank`
- **Location:**
  - `app/src/main/kotlin/app/kestrel/browser/Io.kt:17-20`
  - `app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:207-215,224-245,253-262,311,337,362`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// app/src/main/kotlin/app/kestrel/browser/Io.kt:17-20
    private val pool = ThreadPoolExecutor(
        1, 1, 20, TimeUnit.SECONDS, LinkedBlockingQueue(),
        ThreadFactory { r -> Thread(r, "kestrel-io").apply { priority = Thread.NORM_PRIORITY - 2; isDaemon = true } },
    ).also { it.allowCoreThreadTimeOut(true) }
```
```kotlin
// app/src/main/kotlin/app/kestrel/browser/diag/LiveDiag.kt:207-215, 311, 337, 362
            Io.exec {
                try {
                    val text = try { build() } catch (e: Throwable) { "" }
                    val extras = Extras(settingsMap(), factsWith(screenFacts) + ("manualSend" to (if (manual) 1L else 0L)), stats.kindCounts(), stats.sites())
                    val week = weekView()
                    val advice = Advisor.advise(extras.settings, week.kindCounts(), week.sites(), extras.device).mapNotNull { DiagScrub.line(it.text()) }
                    upload(text, extras, advice, now, manual, done)
                } catch (e: Throwable) { done?.invoke("Could not build the send.") } finally { uploading.set(false) }
            }
...
                if (code == 409 && conflicts < 1) { conflicts++; Thread.sleep(700); continue }
...
            c.connectTimeout = 15_000; c.readTimeout = 20_000; headers(c, token)
...
            c.requestMethod = "PUT"; c.connectTimeout = 15_000; c.readTimeout = 60_000; c.doOutput = true
```
- **Hardware Impact (MT8168B / 2 GB RAM / Android 10 Go):** `Io.exec` is a **1-thread** background executor (`kestrel-io`) shared by `BrowserDb` history/bookmark writes, `LastRun` flush, `Shields` persistence, `CpuMeter`/`ProcMem` sampling, `BackupFlow`, and `KeyboardFlow`. `LiveDiag.request()` (triggered automatically 2 minutes after launch as well as manually), `sendFile()`, and `sendProfile()` (multi-MB gzip profile upload) all run blocking `HttpURLConnection` GET + PUT calls (up to 35 s for `repoState` + 75 s per `put`, plus `Thread.sleep(700)` on HTTP 409) directly on `Io.exec`. Over a flaky/sleeping phone hotspot, `kestrel-io` stalls for 15–90+ seconds:
  - Bookmark toggles, history deletions, NTP refresh queries, and `LastRun` flushes queue up behind the dead socket.
  - If Android 10 Go's LMK kills the process during that stall, queued local writes are lost.
- **Minimal Fix Sketch:**
  Give `LiveDiag` its own single-thread daemon network executor (e.g., `ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS, LinkedBlockingQueue(), ...)` named `"kestrel-diag-net"`). Dispatch `repoState()` and `put()` on `diagNet`, and only hop back to `Io.exec` (or guard `save()`/`load()` with a local lock) for local journal/week file updates. (Update `LiveDiagTest.kt:200` if it checks the worker split.)

---

#### R3-04 — Idle HTTP/2 keep-alive tunnels pin Galaxy A15 5G `PARTIAL_WAKE_LOCK` for up to 10 minutes + unpooled `proxy-down` threads
- **Severity:** `P1 High` | **Category:** `Battery`, `RAM/GC`
- **Location:**
  - `core/src/main/kotlin/app/kestrel/core/courier/ConnectProxy.kt:48,142-162`
  - `courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:60`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// core/src/main/kotlin/app/kestrel/core/courier/ConnectProxy.kt:48, 142-149
    private val idleMs: Long = 10 * 60_000L,
...
    private fun relay(a: Socket, b: Socket) {
        val last = AtomicLong(clock.now())
        a.soTimeout = POLL_MS; b.soTimeout = POLL_MS
        val t = Thread({ pump(b, a, down, last) }, "proxy-down")
        t.isDaemon = true; t.start()
        pump(a, b, up, last)
        try { t.join() } catch (_: InterruptedException) {}
    }
```
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:60
    fun busy(): Boolean = running?.let { it.host.needsService() || (it.proxy?.stats()?.active ?: 0) > 0 } == true
```
- **Hardware Impact (Galaxy A15 5G Battery & Threads):**
  1. **10-minute wake-lock tail:** GeckoView keeps HTTPS/HTTP2 sockets pooled in keep-alive long after a page finishes loading. Because `CourierRuntime.busy()` checks `(it.proxy?.stats()?.active ?: 0) > 0` and `ConnectProxy.idleMs` is 10 minutes, every page load on the tablet pins the A15 5G's `PARTIAL_WAKE_LOCK` for up to 10 full minutes after browsing stops—even with zero bytes moving—while waking 2 threads per idle tunnel every `POLL_MS` (30 s).
  2. **Unpooled threads:** Each CONNECT tunnel runs its upstream pump on `pool` but spawns a brand-new OS thread (`Thread(..., "proxy-down").start()`) for downstream instead of submitting to `pool` (which is already an unbounded cached thread pool). On modern pages opening 15–40 parallel HTTPS connections, this creates unnecessary thread-creation churn and stack allocation on the phone.
- **Minimal Fix Sketch:**
  1. Track `@Volatile private var lastTrafficMs = 0L` in `ConnectProxy` (updated when bytes are pumped in `pump()` and when a tunnel opens in `handle()`), expose `fun recentlyActive(windowMs: Long = 30_000L): Boolean = active.get() > 0 && clock.now() - lastTrafficMs < windowMs`, and use `it.proxy?.recentlyActive() == true` in `CourierRuntime.busy()`.
  2. Run the downstream `pump(b, a, down, last)` via `val fut = pool.submit { pump(b, a, down, last) }` and `fut.get()` instead of `Thread(...).start()`, reusing cached worker threads.

---

#### R3-05 — `CourierRuntime.restart()` races old `pauseAllSystem()` disk checkpoints against new `Engine`/`StreamEngine` `restore()`
- **Severity:** `P1 High` | **Category:** `Bug/Race`
- **Location:** `courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:153-163`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierRuntime.kt:153-163
    @Synchronized fun stop(ctx: Context) {
        val r = running ?: return
        running = null
        try { ctx.applicationContext.getSystemService(ConnectivityManager::class.java)?.let { cm -> r.netCallback?.let { cm.unregisterNetworkCallback(it) } } } catch (e: Exception) { /* already gone */ }
        r.server.stop(); r.proxy?.stop()
        r.engine.pauseAllSystem(); r.streams.pauseAllSystem()               // checkpoints every running download; they carry on at the next start
        r.handler.postDelayed({ r.control.quitSafely() }, 1500)
    }

    /** A new pairing code: stop answering the old tablet at once. */
    fun restart(ctx: Context) { if (running != null) { stop(ctx); start(ctx) } }
```
- **Hardware Impact (Galaxy A15 5G / Data Integrity):** `r.engine.pauseAllSystem()` and `r.streams.pauseAllSystem()` enqueue asynchronous work onto the old `r.control` HandlerThread and `stop()` returns immediately (leaving `r.control` alive for 1,500 ms). `restart()` then immediately calls `start(ctx)`, which instantiates a **new** `Engine`, `StreamEngine`, and `FileStore` pointing at the exact same `downloads.json` and `streams/` directory and calls `restore()`. The old `r.control` thread can still be checkpointing/rewriting `downloads.json` and staging files while the new `Engine`/`StreamEngine` is reading and mutating them, risking corrupt/truncated state or dropped active downloads when rotating the pairing code. Also, `restart()` is not `@Synchronized` around the check-stop-start sequence.
- **Minimal Fix Sketch:**
  Make `restart()` `@Synchronized`, and in `stop(ctx)` (or a `stopSync` helper used by `restart`), post a barrier/latch onto `r.handler` after `pauseAllSystem()` (e.g., `CountDownLatch(1)` with a 1,500 ms timeout) before calling `r.control.quitSafely()` and returning, so the old control thread has finished checkpointing before `start(ctx)` restores from disk. (Avoid calling `restart()` on the UI thread if awaiting, or run `restart()` on a single background executor.)

---

### P2 Medium

#### R3-06 — `CourierService` runs an unconditional 2-second UI-thread loop while idle and renews `WakeLock` Binder IPC every 2 seconds while busy
- **Severity:** `P2 Medium` | **Category:** `Battery`, `CPU/Jank`
- **Location:** `courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:40-52`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// courier/src/main/kotlin/app/kestrel/courier/CourierService.kt:40-52
    private val refresh = object : Runnable {
        override fun run() {
            val t = text()
            if (t != lastText) { lastText = t; getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(t)) }
            val busy = CourierRuntime.busy()
            if (busy && wake?.isHeld != true) {
                // AUD8 F5: NOT reference-counted (as the tablet's DownloadService): renewed every 2 s below, a counted lock kept every renewal and the one release() at the end left it held up to 15 more minutes
                wake = (getSystemService(PowerManager::class.java)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kestrelcourier:downloading").also { it.setReferenceCounted(false); it.acquire(15 * 60_000L) }
            } else if (!busy) { wake?.let { if (it.isHeld) it.release() }; wake = null }
            else if (busy) { wake?.acquire(15 * 60_000L) }                 // renewed while the download goes on
            ui.postDelayed(this, 2000)
        }
    }
```
- **Hardware Impact (Galaxy A15 5G Battery):**
  1. When Courier is sitting idle in the background (ready for tablet requests), `refresh` still fires every 2 seconds forever (1,800 main-thread wakeups/hour), calling `CourierRuntime.views()` (which locks `CourierHost`, copies summaries, and sorts them with `sortedByDescending`) just to re-check an unchanged notification string.
  2. While busy, line 49 calls `wake?.acquire(15 * 60_000L)` every 2 seconds—30× more `PowerManager` Binder IPCs than the tablet's `DownloadService.kt:115`, which renews every 60 seconds.
- **Minimal Fix Sketch:**
  1. Track `lastWakeRenewMs` and only call `wake?.acquire(15 * 60_000L)` if `SystemClock.elapsedRealtime() - lastWakeRenewMs >= 60_000L`.
  2. When `!busy`, either slow the poll interval to 15–30 s or stop polling altogether and wake `refresh` via `CourierRuntime.onProxyActivity` + a `CourierHost` state-change callback (same event-driven pattern as `DownloadService`).

---

#### R3-07 — `Remuxer.kt` allocates 4–12 MiB on the Java heap (`ByteBuffer.allocate`) during MP4 verification and remuxing
- **Severity:** `P2 Medium` | **Category:** `RAM/GC`, `Bug/Race`
- **Location:** `shared-android/kotlin/app/kestrel/platform/Remuxer.kt:60,140,221-222,292-293`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// shared-android/kotlin/app/kestrel/platform/Remuxer.kt:60
            val buf = ByteBuffer.allocate(4 shl 20)
// line 140 (convertParts)
            val buf = ByteBuffer.allocate(maxOf(if (vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0, 2 shl 20).coerceAtMost(8 shl 20))
// lines 221-222 (convertWhole)
            val maxIn = maxOf(if (vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0, 2 shl 20).coerceAtMost(8 shl 20)
            val buf = ByteBuffer.allocate(maxIn)
// lines 292-293 (merge)
            val vBuf = ByteBuffer.allocate(maxOf(if (vf.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) vf.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0, 2 shl 20).coerceAtMost(8 shl 20))
            val aBuf = ByteBuffer.allocate(maxOf(if (af.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) af.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0, 256 shl 10).coerceAtMost(4 shl 20))
```
- **Hardware Impact (`alps 711` / 128 MB ART Heap):** Every completed MP4 stream triggers `verify()`, allocating a 4 MiB `byte[]` on the 128 MB Java heap just to read one sample; `merge()` can allocate up to 8 MiB + 4 MiB = **12 MiB** (~10% of the entire ART heap) simultaneously while GeckoView and the browser UI are live. Furthermore, `MediaExtractor.readSampleData` and `MediaMuxer.writeSampleData` are JNI calls that perform an extra memcpy when handed a heap `ByteBuffer` instead of a direct buffer, and large heap allocations can trigger `OutOfMemoryError` or long stop-the-world GC pauses on 32-bit Android 10 Go.
- **Minimal Fix Sketch:**
  - Use `ByteBuffer.allocateDirect(...)` for `verify()` (and cap `verify()` at 1 MiB unless `KEY_MAX_INPUT_SIZE` is larger) and for video buffers `vBuf` / `buf`.
  - Note: `writeAudio()` calls `buf.array()` to inspect ADTS headers; either keep `aBuf` small (e.g., 256 KiB–512 KiB heap buffer, which is plenty for AAC frames) or read the first 7 bytes via `buf.get(0..6)` so `aBuf` can also be direct.

---

#### R3-08 — `StreamEngine.convertFinished()` ("Make MP4") leaks reopened `src` `Sink` file descriptor
- **Severity:** `P2 Medium` | **Category:** `Bug/Race`
- **Location:**
  - `core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt:374-427`
  - `core/src/main/kotlin/app/kestrel/core/download/Model.kt:224-242`
  - `app/src/main/kotlin/app/kestrel/browser/download/MediaStoreSinks.kt:84-136`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// core/src/main/kotlin/app/kestrel/core/media/StreamEngine.kt:374-388, 422-427
            val src = sinks.reopen(uri, -1)
            if (src == null) { note = "Could not make an MP4: the .ts file is not there any more."; return }
            ...
            if (why != null) {                                                   // the MP4 writer cannot take it: the platform converter may (H.265, for one)
                val f = finisher
                val j = StreamFinisher.Joined(uri, rec.nameStem, "ts", size, rec.priv, rec.destKind, emptyList())
                val c = if (f != null) try { f.convert(j) } catch (e: Throwable) { log("convert failed", e); null } else null
                ...
                swap(job, uri, c.uri, c.name, c.mime, c.size, null); swapped = true
                return
            }
...
        } finally {
            try { out?.discard() } catch (e: Exception) { /* ignore */ }
            synchronized(lock) { job.converting = false; if (!swapped && note != null) rec.note = note; rec.updated = clock.now() }
            persist(rec)
            changed(rec.id)
        }
```
- **Hardware Impact (`alps 711` / Android 10 Go Storage & FD Limit):** `MediaStoreSinks.reopen()` opens a `"rw"` `ParcelFileDescriptor` (`MediaStoreSinks.kt:86`) and `Sink` currently has no `close()` method—only `publish()` and `discard()` close `pfd`. In `convertFinished()`, `src` is never closed on any path:
  1. Every "Make MP4" conversion leaks a Linux FD and a MediaProvider Binder FD until GC finalization.
  2. When `swap()` deletes the old `.ts` file (`sinks.delete(oldUri)`), the unlinked multi-hundred-MB `.ts` inode stays pinned on `/data` (holding disk space on a low-storage tablet) until `ParcelFileDescriptor.finalize()` eventually runs.
- **Minimal Fix Sketch:**
  Add `fun close() {}` to `Sink` in `Model.kt` (closing `pfd` in `MediaSink` and the `RandomAccessFile` in `FileSink`/`StagingSink`). In `StreamEngine.convertFinished()`, store `var src: Sink? = null`, close `src` before handing off to `f.convert(j)` and before `swap()`, and also `try { src?.close() } catch (_: Exception) {}` in `finally`.

---

#### R3-09 — `SqliteStore.loadAll()` executes N+1 SQLite queries on download store startup
- **Severity:** `P2 Medium` | **Category:** `Efficiency`
- **Location:** `app/src/main/kotlin/app/kestrel/browser/download/SqliteStore.kt:56-58`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// app/src/main/kotlin/app/kestrel/browser/download/SqliteStore.kt:56-58
        for (r in out) db.rawQuery("SELECT idx,s_start,s_end,s_cursor FROM segments WHERE dl=? ORDER BY idx", arrayOf(r.id.toString())).use { c ->
            while (c.moveToNext()) r.segs.add(Seg(c.getInt(0), c.getLong(1), c.getLong(2), c.getLong(3)))
        }
        return out
```
- **Hardware Impact (MT8168B eMMC / Cold Start):** For every row in `downloads`—including all completed/failed historical downloads that have zero rows in `segments`—`loadAll()` compiles and executes a separate SQLite query on startup. With 50–200 download records, that is 50–200 redundant SQLite queries and Cursor allocations on slow tablet eMMC during initialization.
- **Minimal Fix Sketch:**
  Replace the per-row loop with a single bulk query keyed by `dl`:
  ```kotlin
  val byId = out.associateBy { it.id }
  db.rawQuery("SELECT dl,idx,s_start,s_end,s_cursor FROM segments ORDER BY dl,idx", null).use { c ->
      while (c.moveToNext()) byId[c.getLong(0)]?.segs?.add(Seg(c.getInt(1), c.getLong(2), c.getLong(3), c.getLong(4)))
  }
  ```

---

#### R3-10 — `Panels.kt` `ListView` adapters ignore `convertView`, inflating fresh layouts and `RippleDrawable`s on every bind/keystroke
- **Severity:** `P2 Medium` | **Category:** `RAM/GC`, `CPU/Jank`
- **Location:** `app/src/main/kotlin/app/kestrel/browser/ui/Panels.kt:61,125,220-239`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// app/src/main/kotlin/app/kestrel/browser/ui/Panels.kt:61 (TabSwitcher)
            override fun getView(i: Int, convert: View?, parent: ViewGroup): View = row(tabs[i])
// line 125 (ListPanel: History / Bookmarks)
            override fun getView(i: Int, convert: View?, parent: ViewGroup): View = row(items[i])
// lines 220-238 (SuggestionList: Omnibox)
            override fun getView(i: Int, convert: View?, parent: ViewGroup): View {
                val r = rows[i]
                val v = LinearLayout(ctx).apply {
                    ...
                    background = ripple(pal.fg, null, 0f)
                }
                v.addView(ImageView(ctx).apply { ... })
                val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                col.addView(label(ctx, r.primary, 16f, pal.fg)...)
                if (r.secondary.isNotEmpty()) col.addView(label(ctx, r.secondary, 12f, pal.muted)...)
                v.addView(col, ...)
                return v
            }
```
- **Hardware Impact (MT8168B / 128 MB Heap / UI Jank):**
  - In `SuggestionList`, every omnibox keystroke calls `notifyDataSetChanged()`, destroying and re-allocating 6–8 `LinearLayout`s, `ImageView`s, `TextView`s, and `RippleDrawable`s on the UI thread while Swoop Keyboard is typing.
  - In `ListPanel` (History/Bookmarks), scrolling through hundreds of history items allocates a brand-new row view hierarchy + `RippleDrawable`s for every single row entering the viewport, causing GC churn and dropped frames on Cortex-A53.
- **Minimal Fix Sketch:**
  Add a small `ViewHolder` (stored in `view.tag`) in `SuggestionList`, `ListPanel`, and `TabSwitcher`: reuse `convert` when non-null (updating text, secondary visibility, icon/tint, and click-listener payload or reading position from `holder.item`), and clear/re-tint on `setPal()`.

---

#### R3-11 — `ThumbStore.kt` double-allocates bitmaps in `scaleTo()`, writes `.webp`/`.page` non-atomically, and evicts 1 extra thumbnail in `trim()`
- **Severity:** `P2 Medium` | **Category:** `RAM/GC`, `Bug/Race`
- **Location:** `app/src/main/kotlin/app/kestrel/browser/ui/ThumbStore.kt:24-27,48-51,80-82`
- **Verbatim Code (`13ed18f0`):**
```kotlin
// app/src/main/kotlin/app/kestrel/browser/ui/ThumbStore.kt:24-27
            val scaled = Bitmap.createScaledBitmap(src, width, h, true)
            val out = scaled.copy(Bitmap.Config.RGB_565, false) ?: scaled
            if (out !== scaled) scaled.recycle()
            out
```
```kotlin
// lines 48-51
            File(d, "$id.webp").outputStream().use {
                bmp.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 60, it)
            }
            File(d, "$id.page").writeText(page)
```
```kotlin
// lines 80-82
        val have = tabs.filter { it.thumb != null && it !== keep }
        if (have.size + (if (keep?.thumb != null) 1 else 0) <= MAX_IN_MEMORY) return
        for (t in have.sortedBy { it.thumbAt }.take(have.size + 1 - MAX_IN_MEMORY)) t.thumb = null
```
- **Hardware Impact (`alps 711` / 128 MB Heap & Crash Safety):**
  1. **Transient 2× bitmap allocation:** `createScaledBitmap` creates an `ARGB_8888` bitmap (4 B/px) and `.copy(RGB_565, false)` immediately allocates a second `RGB_565` bitmap (2 B/px). Drawing directly onto a single `Bitmap.createBitmap(width, h, Bitmap.Config.RGB_565)` via `Canvas` with `Paint(Paint.FILTER_BITMAP_FLAG)` avoids the transient `ARGB_8888` allocation entirely.
  2. **Non-atomic save:** Writing `$id.webp` then `$id.page` directly in place means a crash or LMK kill between lines 50 and 51 leaves the new `.webp` paired with the old `.page` URL (displaying the wrong page's preview if the tab navigates back), or a half-written `.webp`.
  3. **Off-by-one in `trim()`:** Line 81 checks `have.size + (if (keep?.thumb != null) 1 else 0) <= MAX_IN_MEMORY`, but line 82 always drops `have.size + 1 - MAX_IN_MEMORY` even when `keep?.thumb == null`, evicting 1 extra in-memory preview unnecessarily.
- **Minimal Fix Sketch:**
  1. In `scaleTo()`: allocate `Bitmap.createBitmap(width, h, Bitmap.Config.RGB_565)` and draw `src` via `Canvas(out).drawBitmap(src, null, Rect(0, 0, width, h), Paint(Paint.FILTER_BITMAP_FLAG))`.
  2. In `save()`: write to `$id.webp.tmp` and `$id.page.tmp`, then `renameTo` (or write `.page` only after `.webp.tmp` renames cleanly, deleting stale `.page` first).
  3. In `trim()`: `val keepCount = if (keep?.thumb != null) 1 else 0`, check `have.size + keepCount <= MAX_IN_MEMORY`, and `.take(have.size + keepCount - MAX_IN_MEMORY)`.

---

### P3 Low

#### R3-12 — `background.js` `freshHost()` / `main_frame` navigation only clears `'t|' + h`, leaving same-host iframe `'f|' + h` CSS stale
- **Severity:** `P3 Low` | **Category:** `Bug/Race` (AUD8 A4c edge case)
- **Location:** `geckoapp/src/main/assets/kestrel-shields/background.js:730,765,768`
- **Verbatim Code (`13ed18f0`):**
```javascript
// geckoapp/src/main/assets/kestrel-shields/background.js:730
    if (h) { cfgMode.delete(h); cfgAt.delete(h); cssCache.delete('t|' + h); procCache.delete(h); freshHost(h); askCfg(h); }
// lines 765-768
function freshHost(h) { var e = epochOf(h) + 1; hostEpoch.delete(h); hostEpoch.set(h, e); trimMap(hostEpoch, 300); cssWait.delete('t|' + h); procWait.delete(h); }
onMsg(function (m) {
  if (!m || m.k !== 'css' || !m.h) return undefined;
  var key = (m.top ? 't|' : 'f|') + m.h; // the top document and an iframe of the same host get different CSS
```
- **Impact:** When the user toggles Shields on a site and reloads, `onRequest(main_frame)` deletes `'t|' + h` from `cssCache` and `freshHost(h)` deletes `'t|' + h` from `cssWait`, but neither deletes `'f|' + h`. Same-host iframes on the reloaded page continue receiving the pre-toggle cached CSS for up to `CSS_TTL` (60 s).
- **Minimal Fix Sketch:**
  Delete both `'t|' + h` and `'f|' + h` in `onRequest` (`cssCache.delete('t|' + h); cssCache.delete('f|' + h);`) and in `freshHost` (`cssWait.delete('t|' + h); cssWait.delete('f|' + h);`).

---

#### R3-13 — `youtube.js` `attach()` leaks `durationchange` listener when the player element is replaced
- **Severity:** `P3 Low` | **Category:** `RAM/GC`
- **Location:** `geckoapp/src/main/assets/kestrel-shields/youtube.js:49-58`
- **Verbatim Code (`13ed18f0`):**
```javascript
// geckoapp/src/main/assets/kestrel-shields/youtube.js:49-58
      if (p !== player) {
        if (obs) obs.disconnect();
        if (adsObs) { adsObs.disconnect(); adsEl = null; }
        if (active) finish(false);
        player = p; givenUp = false;
        obs = new MutationObserver(check);
        obs.observe(p, { attributes: true, attributeFilter: ['class'] });
        p.addEventListener('durationchange', filmLength, true);
        filmLength();
      }
```
- **Impact:** When YouTube's SPA replaces the `#movie_player` / player container element during navigation, `attach()` disconnects `obs` and `adsObs` on the old `player`, but never calls `player.removeEventListener('durationchange', filmLength, true)`. During long YouTube sessions on 2 GB RAM, stale capture listeners remain attached to detached player nodes (or accumulate if a player node is ever reused).
- **Minimal Fix Sketch:**
  Add `if (player) player.removeEventListener('durationchange', filmLength, true);` right before `player = p;` at line 53 (and also in any teardown path if added).
