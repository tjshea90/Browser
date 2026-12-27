package app.kestrel.browser.download

import app.kestrel.core.url.NetHosts
import app.kestrel.core.url.UrlParts
import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import app.kestrel.browser.Io
import app.kestrel.browser.diag.Health
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.ProcessLife
import app.kestrel.core.courier.FETCHER_LAN
import app.kestrel.core.courier.LanFetcher
import app.kestrel.core.courier.LocalDownloads
import app.kestrel.core.courier.PhoneBackend
import app.kestrel.core.download.HttpSemantics
import app.kestrel.core.download.Clock
import app.kestrel.core.download.Config
import app.kestrel.core.download.DEST_APP_PRIVATE
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DownloadView
import app.kestrel.core.download.MiniTracker
import app.kestrel.core.download.Engine
import app.kestrel.core.download.FetchRequest
import app.kestrel.core.download.Fetcher
import app.kestrel.core.download.NetGate
import app.kestrel.core.download.RateLimiter
import app.kestrel.core.download.Source
import app.kestrel.core.download.Spawner
import app.kestrel.core.media.StreamEngine
import app.kestrel.core.media.StreamSource
import app.kestrel.core.net.NetProfile
import app.kestrel.platform.Remuxer
import app.kestrel.core.shield.DataSaver
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The app's one download engine and everything around it: its control thread, the network gate, notifications for finished files. The activities only talk to this
 * object (and never hold download state), so switching apps or rotating the screen cannot lose or restart anything; [DownloadService] keeps the process alive.
 */
object DownloadController {
    private var engine: Engine? = null
    /** The one speed limit of every download (Settings > Downloads); shared by both engines. */
    @Volatile private var limiter: RateLimiter? = null

    /** Settings: KB/s over all downloads together, 0 = no limit. Takes effect at once, also for downloads in progress. */
    fun setSpeedLimit(kbps: Int) { userKBps = kbps.coerceAtLeast(0); applyLimit() }

    // While the page the owner is looking at loads, downloads step aside: 2-3 download connections took about half of a slow link from a page that opens 10-20 of its own (research/PERF_KOTLIN.md K7).
    // The limiter gets the lower of the owner's limit and PAGE_KBPS while a page loads; it ends 1.5 s after the page finished and, whatever happens, after 30 s (a stuck load must not slow downloads for ever).
    @Volatile private var userKBps = 0
    @Volatile private var yieldToPages = true
    @Volatile private var pageBusy = false
    /** The rate on the owner's normal (carrier-capped) hotspot; behind LinkMeter's tunnel the network profile asks for more ([setPageYieldKBps], core/net/NetProfile.kt). */
    const val PAGE_KBPS = NetProfile.PAGE_YIELD_KBPS
    @Volatile private var pageKBps = PAGE_KBPS
    private val pageIdle = Runnable { pageBusy = false; applyLimit() }

    fun setYieldToPages(on: Boolean) { yieldToPages = on; applyLimit() }

    /** The profile for the network in force says how much a loading page needs from the link (150 KB/s on the capped hotspot, more behind LinkMeter's tunnel). Takes effect at once. */
    fun setPageYieldKBps(kbps: Int) { pageKBps = kbps.coerceIn(50, 4000); applyLimit() }

    /** The rate downloads are held to while a page loads, as set by the network profile (Diagnostics). */
    val pageYieldKBps: Int get() = pageKBps

    /** The page in front started ([on] = true) or finished loading. */
    fun pageLoading(on: Boolean) {
        if (!::handler.isInitialized) return
        handler.removeCallbacks(pageIdle)
        if (on) { pageBusy = true; handler.postDelayed(pageIdle, 30_000) } else handler.postDelayed(pageIdle, 1500)
        applyLimit()
    }

    // RVW3 PB3: downloads also step aside while Kestrel's own player plays a film (full screen or inside the page). Two or three download connections took about half of the 5 Mbit/s hotspot from an HLS film that needs
    // about 2.5 Mbit/s: the player stepped down a picture size or stalled. The player renews a short lease once a second while it plays ([filmPlaying]); a lease that is not renewed ends by itself after
    // [FILM_LEASE_MS] (a player that died can never leave the downloads slow), and [filmStopped] ends it at once. Same Settings switch as the page rule.
    @Volatile private var filmBusy = false
    @Volatile private var filmRenewedAt = 0L
    private val filmIdle = Runnable { filmBusy = false; applyLimit() }
    const val FILM_KBPS = 250
    const val FILM_LEASE_MS = 5_000L

    /** Kestrel's own player is playing (called about once a second by its tick). */
    fun filmPlaying() {
        if (!::handler.isInitialized) return
        val now = android.os.SystemClock.uptimeMillis()
        if (filmBusy && now - filmRenewedAt < 1000L) return            // renewed a moment ago
        filmRenewedAt = now
        handler.removeCallbacks(filmIdle); handler.postDelayed(filmIdle, FILM_LEASE_MS)
        if (!filmBusy) { filmBusy = true; applyLimit() }
    }

    /** Kestrel's own player ended or went away: downloads go back to their own speed at once. */
    fun filmStopped() {
        if (!::handler.isInitialized) return
        handler.removeCallbacks(filmIdle)
        if (filmBusy) { filmBusy = false; applyLimit() }
    }

    /**
     * What the limiter is set to right now, in KB/s (0 = no limit). Pure: the one place the rules meet. A loading page leaves downloads [pageKBps]; a playing film leaves them the larger of [pageKBps] and [FILM_KBPS]
     * (250 KB/s = 2 Mbit/s: with the film's 2.5 Mbit/s that is most of a 5 Mbit/s hotspot, and behind the fast tunnel the profile's own page rate is already large); the owner's own lower limit always wins.
     */
    fun effectiveKBps(userKBps: Int, pageBusy: Boolean, yieldToPages: Boolean, pageKBps: Int = PAGE_KBPS, filmBusy: Boolean = false): Int {
        var limit = userKBps.coerceAtLeast(0)
        if (yieldToPages) {
            if (pageBusy) limit = if (limit <= 0) pageKBps else minOf(limit, pageKBps)
            if (filmBusy) { val cap = maxOf(pageKBps, FILM_KBPS); limit = if (limit <= 0) cap else minOf(limit, cap) }
        }
        return limit
    }

    private fun applyLimit() { limiter?.bytesPerSec = effectiveKBps(userKBps, pageBusy, yieldToPages, pageKBps, filmBusy) * 1024L }
    /** The second engine: segmented streams (HLS) into one file. Same list, same notifications; its ids live above 1e9 ([StreamEngine.owns]). */
    private var streams: StreamEngine? = null
    private var streamStore: StreamStoreFiles? = null
    /** Downloads the phone does for the tablet (Settings > Downloads > Download on my phone). Its rows live between the two engines' ids. */
    @Volatile private var phone: PhoneBackend? = null
    private lateinit var app: Context
    private lateinit var handler: Handler
    private val fetchers = ConcurrentHashMap<Int, Fetcher>()
    private val uiListeners = CopyOnWriteArrayList<() -> Unit>()
    private val dirty = AtomicBoolean(false)
    @Volatile private var netOnline = true
    @Volatile private var netMetered = true
    private var netCallback: ConnectivityManager.NetworkCallback? = null
    private val lastStates = HashMap<Long, DlState>()
    // AUD10 F2: a download that ends between two snapshots (under 250 ms) was never seen in another state, so "finished" stayed silent. Once the rows of the last run are known (seeded), a row
    // seen for the first time already finished is announced too, but only if it was made in this process (initAtMs): rows read back from disk stay quiet. Main thread only.
    private var seeded = false
    @Volatile private var initAtMs = 0L
    private var lastStoreFailures = 0
    /**
     * Threads of the download engine (control thread + workers): nice 9 while the browser is on screen, normal priority otherwise (full speed with the screen off).
     * Nice 9, not 10: Android moves every thread at nice 10 or more into its BACKGROUND scheduling group (a small share of few cores; research/HW_SPEED.md H1), where a download at Fast Wi-Fi speed
     * (3-5 MB/s through TLS and three workers) crawls. At nice 9 the thread stays in the foreground group but has about an eighth of the weight of a normal one, so it still yields to the UI
     * and to Gecko and only takes cores they leave idle; the rate limit while a page loads stays the real protection (research/REVIEW-EXTERNAL-1.md 6.2, EX-9).
     */
    private val engineTids = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
    private fun threadPrio(): Int = priorityFor(ProcessLife.uiVisible)

    /** The priority of a download thread (nice value) for a browser that is on screen or not; public for its test. */
    fun priorityFor(uiVisible: Boolean): Int =
        if (uiVisible) Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE else Process.THREAD_PRIORITY_DEFAULT

    /** Diagnostics (AO2): the size each recent stream download was shown with before it started, against what the file came to (no names: pasted Diagnostics end up in a public repo). */
    fun sizeLine(): String = "Video size estimates: " + (streams?.sizeReport() ?: "no stream download has run yet this run")

    /** Diagnostics (EX-13): how long a connection sits idle between two windows of a download. */
    fun windowGapLine(): String {
        val g = engine?.windowGaps() ?: return "Download windows: no download has run yet this run"
        if (g[0] == 0L) return "Download windows: no window boundary seen yet this run (a download needs more than one window)"
        return "Download windows: ${g[0]} boundaries, the connection idles ${g[1] / g[0]} ms on average and ${g[2]} ms at most between two windows (each costs one request round trip; research/REVIEW-EXTERNAL-1.md 6.3)"
    }

    /** The browser came to the front / went away: re-prioritise every engine thread. */
    fun uiVisibilityChanged() {
        val p = threadPrio()
        for (tid in engineTids) try { Process.setThreadPriority(tid, p) } catch (e: Exception) { /* the thread has ended */ }
    }

    /** Another engine's fetcher (kind 1 = Firefox's network stack in Kestrel G). Kind 0 is always HttpURLConnection. */
    fun setFetcher(kind: Int, f: Fetcher) { fetchers[kind] = f }

    @Synchronized fun init(ctx: Context): Engine {
        engine?.let { return it }
        app = ctx.applicationContext
        initAtMs = System.currentTimeMillis()
        val ht = HandlerThread("kestrel-downloads", threadPrio()).also { it.start(); engineTids.add(it.threadId) }
        handler = Handler(ht.looper)
        val control = Executor { r -> handler.post(r) }
        fetchers.putIfAbsent(0, UrlConnectionFetcher())
        fetchers.putIfAbsent(FETCHER_LAN, LanFetcher())            // the finished file on the phone, over the hotspot's own network
        refreshNet()
        val net = object : NetGate {
            override val online: Boolean get() = netOnline
            override val metered: Boolean get() = netMetered
        }
        val low = app.getSystemService(ActivityManager::class.java)?.isLowRamDevice != false
        val prefs = Prefs.get(app)
        val cfg = Config(maxActive = prefs.dlActive, maxConnsTotal = if (low) 3 else 6, maxConnsPerDownload = if (prefs.dlConns in 1..3) prefs.dlConns else if (low) 3 else 4, directMp4 = !debugRawTs(app))
        userKBps = prefs.dlLimitKBps; yieldToPages = prefs.dlYield
        val lim = RateLimiter().also { it.bytesPerSec = effectiveKBps(userKBps, pageBusy, yieldToPages, pageKBps) * 1024L }
        limiter = lim
        val e = Engine(
            { fetchers[it] ?: fetchers[0] }, AppSinks(MediaStoreSinks(app), FileSinks(File(app.filesDir, "updates"))), SqliteStore(app), net, control, Clock.System, cfg,
            Spawner { name, task ->
                Thread({
                    val tid = Process.myTid(); engineTids.add(tid)
                    try { Process.setThreadPriority(threadPrio()); task.run() } finally { engineTids.remove(tid) }
                }, name).also { it.isDaemon = true; it.start() }
            },
            limiter = lim,
        )
        e.addListener(object : Engine.Listener {
            override fun onChanged(id: Long) { uiChanged() }
            override fun onFailed(v: DownloadView) { noteFailed(v) }
        })
        engine = e
        val store = StreamStoreFiles(File(app.filesDir, "streams"), File(app.cacheDir, "streams-private")).also { streamStore = it }
        val streamSinks = AppSinks(MediaStoreSinks(app), FileSinks(File(app.filesDir, "updates")))
        val st = StreamEngine(
            { fetchers[it] ?: fetchers[0] }, streamSinks, store, net, control, Clock.System, cfg,
            Spawner { name, task ->
                Thread({
                    val tid = Process.myTid(); engineTids.add(tid)
                    try { Process.setThreadPriority(threadPrio()); task.run() } finally { engineTids.remove(tid) }
                }, name).also { it.isDaemon = true; it.start() }
            },
            Remuxer(app, streamSinks, note = { a, b, c -> Health.log(a, b, c) }),
            { msg, t -> android.util.Log.w(Io.TAG, msg, t); Health.log("stream", msg.take(140)) },
            limiter = lim,
        )
        st.addListener(object : StreamEngine.Listener { override fun onChanged(id: Long) { uiChanged() } })
        streams = st
        val pb = PhoneBridge.create(app, object : LocalDownloads {
            override fun enqueue(src: Source): Long = e.enqueue(src)
            override fun enqueueStream(src: StreamSource): Long = st.enqueue(src)
            override fun view(id: Long): DownloadView? = if (st.owns(id)) st.view(id) else e.view(id)
        }) { uiChanged() }
        phone = pb
        PageProxy.init(app)                                   // pages through the phone: starts its own light thread, only does anything once a phone is paired and the helper is on
        control.execute {
            store.wipePrivate()                                              // CF2-F3: left-over private segment files go on the downloads thread, before anything can write there (every enqueue is queued behind this); it was a delete on the UI thread at start
            e.restore(); st.restore(); e.resumeInterrupted(); st.resumeInterrupted()
            pb.restore(); if (PhoneBridge.wanted(app)) pb.start()            // after the engines: the rows from the last run find their downloads again
            restored = true                                                  // DM1: now the small window may take the list as "old news"
            uiChanged()
        } // what the last run was in the middle of carries on by itself
        return e
    }

    /** DEBUG builds only: `adb shell setprop debug.kestrel.rawts 1` makes stream downloads the old way (a joined .ts), so "Make MP4" can be tried on a real .ts row. */
    private fun debugRawTs(ctx: Context): Boolean {
        if ((ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return false
        return try { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "debug.kestrel.rawts") == "1" } catch (e: Throwable) { false }
    }

    // ---- commands (all asynchronous; the engine serialises them on its control thread)

    /**
     * ND6 (the owner's failed Proton Drive download left no line in the diagnostics): every failed download counts `download.failed.<reason>` and writes one line with the reason, the HTTP status,
     * the site, how far it got. A private download leaves nothing (the owner's rule: nothing from a private tab is saved or sent); the site name goes through [Health.log], which masks it while a private tab exists.
     */
    private fun noteFailed(v: DownloadView) {
        if (v.priv) return
        val why = v.reason.name.lowercase()
        Health.count("download.failed.$why")
        Health.log("download", "failed", "$why http=${v.detail} host=${v.host ?: ""} done=${v.done} total=${v.total}")
    }

    /** Queue a download and make sure the foreground service is running. Called from the UI thread; nothing here touches disk or network on it. */
    fun enqueue(ctx: Context, src: Source, onId: ((Long) -> Unit)? = null) {
        val e = init(ctx)
        val pb = phone
        // after restore() on the same thread, so new ids never clash with stored ones; the phone may take the download over (Settings > Download on my phone)
        handler.post { val id = pb?.offload(src) ?: e.enqueue(src); onId?.invoke(id) }
        DownloadService.start(ctx)
    }

    /** Queue a video stream (an HLS playlist the user picked a quality of) and make sure the foreground service is running. */
    fun enqueueStream(ctx: Context, src: StreamSource, onId: ((Long) -> Unit)? = null) {
        init(ctx)
        val s = streams ?: return
        val pb = phone
        // the phone may take a video over too (it downloads the segments, writes the MP4 and the tablet copies it); decided on the control thread like a plain download
        handler.post { val id = pb?.offloadStream(src) ?: s.enqueue(src); onId?.invoke(id) }
        DownloadService.start(ctx)
    }

    /**
     * Fetch a small text (a playlist) through the same network stack the downloads use (Firefox's, so the page's cookies apply) and hand it to [onDone] on the UI thread;
     * null = it could not be read. At most 4 MB.
     */
    fun fetchText(ctx: Context, url: String, headers: Map<String, String>, kind: Int, priv: Boolean, account: String? = null, onDone: (String?) -> Unit) = fetchTextStatus(ctx, url, headers, kind, priv, account) { text, _ -> onDone(text) }

    /** [fetchText] that also says what the server answered: the HTTP status (-1 = no answer at all: a network error, a timeout). Lets the caller try other request headers after a 401 / 403. */
    /**
     * RVW1 S3: these two helpers are the finder's own probes (a playlist read, a size question, a first-bytes look) at addresses a PAGE named, with the profile's cookies and no click. Not at a device on the owner's own
     * network unless the page asking is itself local ([NetHosts.probeAllowed]); the page's host is the Referer / Origin the probe repeats.
     */
    private fun probeAllowed(url: String, headers: Map<String, String>): Boolean {
        val target = UrlParts.hostOf(url) ?: return false
        val page = UrlParts.hostOf(headers["Referer"] ?: headers["Origin"] ?: "") ?: ""
        return NetHosts.probeAllowed(target, page)
    }

    // AUD7 P2-2: the network looks below (a playlist, a file's first bytes) used to wait in the ONE shared IO lane behind database work and list compiles, and a slow server held up every
    // save behind them. They get their own lane, at the same low priority, so neither side waits on the other.
    private val probePool = java.util.concurrent.ThreadPoolExecutor(
        1, 1, 20, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue(),
        java.util.concurrent.ThreadFactory { r -> Thread(r, "kestrel-probe").apply { priority = Thread.NORM_PRIORITY - 2; isDaemon = true } },
    ).also { it.allowCoreThreadTimeOut(true) }

    private fun probe(block: () -> Unit) {
        probePool.execute { try { block() } catch (t: Throwable) { android.util.Log.w(Io.TAG, "probe task failed", t) } }
    }

    fun fetchTextStatus(ctx: Context, url: String, headers: Map<String, String>, kind: Int, priv: Boolean, account: String? = null, onDone: (String?, Int) -> Unit) = fetchTextFinal(ctx, url, headers, kind, priv, account) { text, status, _ -> onDone(text, status) }

    /** [fetchTextStatus] that also says the address the answer really came from after redirects (RVW1 V10: relative addresses in a playlist resolve against it); null when the request got no answer. */
    fun fetchTextFinal(ctx: Context, url: String, headers: Map<String, String>, kind: Int, priv: Boolean, account: String? = null, onDone: (String?, Int, String?) -> Unit) {
        init(ctx)
        if (!probeAllowed(url, headers)) { Io.ui { onDone(null, -1, null) }; return }
        probe {
            var text: String? = null
            var status = -1
            var finalUrl: String? = null
            try {
                val f = fetchers[kind] ?: fetchers[0]!!
                val resp = f.open(FetchRequest(url, -1, -1, null, headers, 15_000, 20_000, priv, account))
                try {
                    status = resp.status
                    finalUrl = resp.finalUrl
                    if (resp.status in 200..299) {
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        val body = resp.body
                        while (body != null) { val n = body.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > 4 * 1024 * 1024) { out.reset(); break } }
                        if (out.size() > 0) text = out.toString("UTF-8")
                    }
                } finally { try { resp.close() } catch (e: Exception) { /* ignore */ } }
            } catch (e: Exception) { /* null: the caller says so */ }
            Io.ui { onDone(text, status, finalUrl) }
        }
    }

    /** A byte range of a file (a media file's first bytes, its `moov` box), at most [to]-[from]+1 bytes, handed to [onDone] on the UI thread; null = it could not be read. */
    fun fetchBytes(ctx: Context, url: String, from: Long, to: Long, headers: Map<String, String>, kind: Int, priv: Boolean, account: String? = null, onTotal: ((Long) -> Unit)? = null, onStatus: ((Int) -> Unit)? = null, onDone: (ByteArray?) -> Unit) {
        init(ctx)
        if (!probeAllowed(url, headers)) { Io.ui { onStatus?.invoke(-1); onDone(null) }; return }
        probe {
            var data: ByteArray? = null
            var total = -1L
            var status = -1
            try {
                val f = fetchers[kind] ?: fetchers[0]!!
                val resp = f.open(FetchRequest(url, from, to, null, headers, 15_000, 20_000, priv, account))
                try {
                    status = resp.status
                    // the size of the whole file: the end of "Content-Range: bytes 0-0/48213", or the plain length of a reply that ignored Range
                    total = HttpSemantics.probeTotal(resp.status, resp.header("Content-Range"), resp.header("Content-Length"), resp.header("Content-Type")) // RVW4: a web page at an address that only ends like a video is no file
                    if (resp.status == 200 || resp.status == 206) {
                        val want = (to - from + 1).coerceAtMost(8L * 1024 * 1024).toInt()
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        val body = resp.body
                        var skip = if (resp.status == 200) from else 0L // a server that ignored Range sent the file from its start
                        while (body != null && out.size() < want) {
                            val n = body.read(buf); if (n < 0) break
                            var off = 0; var len = n
                            if (skip > 0) { val s = minOf(skip, len.toLong()).toInt(); skip -= s; off += s; len -= s }
                            if (len > 0) out.write(buf, off, minOf(len, want - out.size()))
                        }
                        if (out.size() > 0) data = out.toByteArray()
                    }
                } finally { try { resp.abort() } catch (e: Exception) { /* ignore */ }; try { resp.close() } catch (e: Exception) { /* ignore */ } }
            } catch (e: Exception) { /* null: the caller carries on without it */ }
            Io.ui { if (total > 0 && onTotal != null) onTotal(total); onStatus?.invoke(status); onDone(data) }
        }
    }

    private fun isStream(id: Long) = streams?.owns(id) == true

    /** The downloads the user sees (the Downloads screen, "Delete old installers"): not the app's own update file. */
    /** PDL1: a download is being saved from the browser engine's own stream (a page is feeding it): the tab of that page must not be put to sleep. */
    fun handedRunning(): Boolean = engine?.handedRunning() ?: false
    /** PDL1: the phone took this download over, so the engine's own stream of it is not needed. */
    fun isPhoneRow(id: Long): Boolean = isPhone(id)

    fun views(): List<DownloadView> = allViews().filter { it.kind != DEST_APP_PRIVATE }
    /** Everything the engines hold, update downloads included (the service notification, the updater). */
    fun allViews(): List<DownloadView> {
        // the notification, the Downloads screen and the updater all ask within the same tick: one snapshot (each is a pass over every download under the engine's lock) serves them all
        val now = android.os.SystemClock.uptimeMillis()
        val c = viewCache
        if (c != null && now - viewCacheAt < 150) return c
        val pb = phone
        val raw = (engine?.views() ?: emptyList()) + (streams?.views() ?: emptyList())
        // a row of the tablet's own engine that came from a download on the phone says so (and keeps the time the owner started it)
        val mine = if (pb == null) raw else raw.map { r -> val n = pb.noteFor(r.id); if (n == null) r else withNote(r, n, pb.createdFor(r.id), pb.originHostFor(r.id)) }
        val v = (mine + (pb?.views() ?: emptyList())).sortedByDescending { it.created }
        viewCache = v; viewCacheAt = now
        return v
    }
    private fun withNote(v: DownloadView, note: String, created: Long?, host: String?): DownloadView = DownloadView(
        v.id, v.state, v.reason, v.detail, v.name, v.mime, host ?: v.host, v.total, v.done, v.bytesPerSec, v.etaSec, v.connections, v.priv, v.destUri, created ?: v.created, v.updated, v.actions, v.kind, v.estimated,
        if (v.note.isNullOrEmpty()) note else note + ". " + v.note,
    )
    /**
     * The small download window's memory lives as long as the PROCESS (DM1): a window re-created with the activity keeps what it knew, and a new process starts from "everything in the list is old news".
     * [restored] turns true once the rows of the last run have been read and the interrupted downloads have been carried on: until then the list is incomplete and must not be taken as the starting point.
     */
    val mini = MiniTracker()
    @Volatile var miniHidden = false
    @Volatile var restored = false
    @Volatile private var viewCache: List<DownloadView>? = null
    @Volatile private var viewCacheAt = 0L
    private fun isPhone(id: Long) = phone?.owns(id) == true
    fun view(id: Long): DownloadView? = if (isPhone(id)) phone?.view(id) else if (isStream(id)) streams?.view(id) else engine?.view(id)
    fun pause(id: Long) { if (isPhone(id)) phone?.pause(id) else if (isStream(id)) streams?.pause(id) else engine?.pause(id) }
    fun resume(ctx: Context, id: Long) { mini.requested(id); init(ctx); if (isPhone(id)) phone?.resume(id) else if (isStream(id)) streams?.resume(id) else engine?.resume(id); DownloadService.start(ctx) }
    /** "Start now": jump the waiting line (the tablet's own byte downloads only; videos and phone downloads have no line of their own). */
    fun startNow(ctx: Context, id: Long) { init(ctx); if (!isPhone(id) && !isStream(id)) engine?.startNow(id); DownloadService.start(ctx) }
    fun move(id: Long, up: Boolean) { if (!isPhone(id) && !isStream(id)) engine?.move(id, up) }
    fun cancel(id: Long) { if (isPhone(id)) phone?.cancel(id) else if (isStream(id)) streams?.cancel(id) else engine?.cancel(id) }
    fun restart(ctx: Context, id: Long) { mini.requested(id); init(ctx); if (isPhone(id)) phone?.restart(id) else if (isStream(id)) streams?.restart(id) else engine?.restart(id); DownloadService.start(ctx) }
    fun remove(id: Long, deleteFile: Boolean) { if (isPhone(id)) phone?.remove(id) else if (isStream(id)) streams?.remove(id, deleteFile) else engine?.remove(id, deleteFile) }
    /** "Make MP4" on a finished stream that was kept as a .ts. */
    fun makeMp4(ctx: Context, id: Long) { init(ctx); if (isStream(id)) streams?.makeMp4(id); DownloadService.start(ctx) }   // the service keeps the process alive while the file is converted
    /** VDL1, "Fix length" on a finished video that an older version saved in pieces (players show 0:00): its index is added in place. */
    fun fixVideo(ctx: Context, id: Long) { init(ctx); if (isStream(id)) streams?.fixVideo(id); DownloadService.start(ctx) }
    fun clearFinished() { engine?.clearFinished(); streams?.clearFinished(); phone?.clearFinished() }

    private val installerName = Regex("""^kestrel(-g)?[-_].*\.apk$""", RegexOption.IGNORE_CASE)

    /**
     * Kestrel's own installers that this app downloaded earlier (one per release from GitHub, about 92 MB each) and that still sit in Downloads: the easiest room to give back
     * when an update says "not enough storage". Only files the download manager itself knows are listed.
     */
    fun oldInstallers(): List<DownloadView> = views().filter { it.state == DlState.COMPLETED && installerName.matches(it.name) }

    /** Delete those files (and their entries); returns how many bytes they held. */
    fun deleteOldInstallers(): Long {
        val list = oldInstallers()
        var bytes = 0L
        for (v in list) { bytes += maxOf(v.total, v.done); engine?.remove(v.id, true) }
        return bytes
    }
    fun pauseAll() { engine?.pauseAll(); streams?.pauseAll() }
    /** RVW2: pause everything because the SYSTEM asked (the foreground-service time limit): they resume by themselves when the app is opened or the system allows. */
    fun pauseAllSystem() { engine?.pauseAllSystem(); streams?.pauseAllSystem() }
    fun resumeAll(ctx: Context) { for (v in views()) mini.requested(v.id); init(ctx).resumeAll(); streams?.resumeAll(); DownloadService.start(ctx) }
    fun tick() { engine?.tick(); streams?.tick() }
    fun needsService(): Boolean = (engine?.needsService() ?: false) || (streams?.needsService() ?: false) || (phone?.needsService() ?: false)
    fun counts(): IntArray {
        val a = engine?.counts() ?: intArrayOf(0, 0, 0); val b = streams?.counts() ?: intArrayOf(0, 0, 0)
        var running = 0; var queued = 0; var paused = 0
        for (v in phone?.views() ?: emptyList()) when (v.state) {
            DlState.QUEUED -> queued++
            DlState.PAUSED_USER, DlState.PAUSED_SYSTEM, DlState.NEEDS_DECISION -> paused++
            DlState.CANCELED -> {}
            else -> running++                                    // asking, running, waiting for the phone: the tablet is on it
        }
        return intArrayOf(a[0] + b[0] + running, a[1] + b[1] + queued, a[2] + b[2] + paused)
    }

    fun addListener(l: () -> Unit) { uiListeners.add(l) }
    fun removeListener(l: () -> Unit) { uiListeners.remove(l) }

    /** At most 4 UI updates a second, whatever the engine reports. Also raises the "finished" / "failed" notifications. */
    private fun uiChanged() {
        if (!dirty.compareAndSet(false, true)) return
        Io.main.postDelayed({
            dirty.set(false)
            val wasRestored = restored                                       // read BEFORE the snapshot: rows of the last run are all in it once this is true
            val now = allViews()
            for (v in now) {
                val before = lastStates.put(v.id, v.state)
                val terminal = v.state == DlState.COMPLETED || v.state == DlState.FAILED
                val fresh = before == null && seeded && v.created >= initAtMs
                // the update file has its own notifications (UpdateNotifier)
                if (v.kind != DEST_APP_PRIVATE && terminal && ((before != null && before != v.state) || fresh)) Notifier.finished(app, v)
            }
            if (wasRestored) seeded = true
            lastStates.keys.retainAll(now.map { it.id }.toSet())
            val sf = engine?.storeFailures ?: 0                              // AUD10 F6: the download list could not be written (full or failing disk): counted, never silent
            if (sf > lastStoreFailures) { repeat(sf - lastStoreFailures) { Health.count("download.store.failed") }; Health.log("download", "store-failed", "n=$sf") }
            lastStoreFailures = sf
            for (l in uiListeners) l()
        }, 250)
    }

    // ---- network (watched only while the service runs)

    fun startNetWatch() {
        if (netCallback != null) return
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { changed() }
            override fun onLost(network: Network) { changed() }
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { changed() }
            private fun changed() { refreshNet(); engine?.onNetwork(); streams?.onNetwork(); phone?.onNetwork(); PageProxy.refresh() }
        }
        try { cm.registerDefaultNetworkCallback(cb, handler); netCallback = cb } catch (e: Exception) { /* the engine's own failure handling still works */ }
    }

    fun stopNetWatch() {
        val cb = netCallback ?: return
        netCallback = null
        try { app.getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } catch (e: Exception) { /* already gone */ }
    }

    private fun refreshNet() {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        netOnline = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) // "validated" is only a guess on a hotspot: online unless there is no network at all
        netMetered = cm.isActiveNetworkMetered && Prefs.get(app).dataSaver != DataSaver.OFF   // the owner's hotspot is unmetered: the engine only acts metered when the saver is on
    }
}
