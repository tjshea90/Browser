package app.kestrel.browser.update

import android.app.PendingIntent
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.os.storage.StorageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import app.kestrel.browser.Flavor
import app.kestrel.browser.Io
import app.kestrel.browser.diag.Health
import app.kestrel.core.download.Source
import app.kestrel.core.download.Format
import app.kestrel.core.download.DlState
import app.kestrel.core.download.DEST_APP_PRIVATE
import app.kestrel.browser.download.DownloadController
import app.kestrel.browser.download.MediaStoreSinks
import app.kestrel.core.download.Sink
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.ProcessLife
import app.kestrel.browser.readCapped
import app.kestrel.core.update.DexMetadata
import app.kestrel.core.update.InstallWait
import app.kestrel.core.update.Release
import app.kestrel.core.update.ReleaseAsset
import app.kestrel.core.update.AutoUpdate
import app.kestrel.core.update.EngineWatch
import app.kestrel.core.update.UpdateLogic
import app.kestrel.core.update.UpdateOffer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLException

/**
 * In-app updates from GitHub Releases (owner request: "when github makes a new release the app itself will see it and I can update the browser inside of the app").
 *
 * Check: ONE small conditional request to the Releases API when the app opens, at most once a day (an ETag makes "nothing new" a 304 with no body), or when the user
 * taps Check now. Nothing runs in the background, so the metered hotspot is never touched behind the owner's back.
 * Download: only after the user taps it (the dialog states the size, and that the link is metered). Resumable (HTTP Range), checked against the SHA-256 that the
 * release itself publishes, kept in the app's private storage.
 * Install: through Android's PackageInstaller, which only accepts an APK signed with the SAME certificate as the installed app (the pinned key in signing/CERT_SHA256),
 * so even a tampered download could not replace the app. Android asks the user to confirm; "Install unknown apps" must be allowed for this app once.
 * Pure decisions (which release, checksum, resume) live in core/UpdateLogic and are unit-tested.
 */
object UpdateManager {
    enum class Phase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, INSTALLING, NEEDS_PERMISSION, NEEDS_SPACE, ERROR }

    class State(
        val phase: Phase,
        val offer: UpdateOffer? = null,
        val done: Long = 0,
        val total: Long = 0,
        val message: String = "",
        val checkedAt: Long = 0,
        val installedName: String = "",
        /**
         * NEEDS_SPACE only: bytes still to free (rounded up to 10 MB); the free space the installer can count on now (free + caches it may clear); whether the downloaded file is still there;
         * what the install itself takes (APK + unpacked libraries + optimised code); and the part of the storage Android insists on keeping free afterwards (min(5 % of the partition, 500 MiB), see [reserveBytes]).
         */
        val shortBy: Long = 0,
        val freeNow: Long = 0,
        val fileKept: Boolean = true,
        val installedBytes: Long = 0,
        val reserveBytes: Long = 0,
        /**
         * NEEDS_SPACE only: what Android keeps free before it installs this update in place ([needInPlace], reserve + the update + room to unpack it), what an uninstall of this app would hand back
         * ([ownBytes]) of which [cacheBytes] is cache the browser can clear alone, and what the other way (uninstall first) would leave free ([otherFreeAfter]) against what the fresh install needs ([otherNeed]).
         */
        val needInPlace: Long = 0,
        val ownBytes: Long = 0,
        val cacheBytes: Long = 0,
        val otherFreeAfter: Long = 0,
        val otherNeed: Long = 0,
    ) {
        val otherShort: Long get() = if (otherFreeAfter >= otherNeed) 0L else otherNeed - otherFreeAfter
    }

    @Volatile var state = State(Phase.IDLE)
        private set

    /** Tests only: put the sheet into a given state without the network and the installer. */
    internal fun setStateForTest(s: State) { state = s }

    /**
     * A HINT for the AVAILABLE / READY sheets (the owner's rule stays: the installer is always tried): would Android's installer find room for this update once it is here? Measured off the UI thread
     * when the sheet opens, so nobody spends 99 MB of hotspot data on a file the installer then refuses (the owner's tablet, alpha27 Diagnostics: 1.62 GB free; alpha28-alpha30 said about 3.1 GB was needed, which was a wrong reserve: it is about 1 GB).
     */
    class SpaceHint(val tag: String, val shortBy: Long, val free: Long, val need: Long, val cacheBytes: Long, val reserve: Long = 0L)
    @Volatile var spaceHint: SpaceHint? = null
        private set

    /** Tests only. */
    internal fun setSpaceHintForTest(h: SpaceHint?) { spaceHint = h }

    fun hintSpace(ctx: Context) {
        val offer = state.offer ?: return
        if (state.phase != Phase.AVAILABLE && state.phase != Phase.READY) return
        val app = ctx.applicationContext
        Thread({
            try {
                val apk = File(dir(app), offer.apkName)
                val kept = apk.isFile && sp(app).getString("verified", null) == offer.tag
                val s = space(app, offer, if (kept) apk else null, pending = if (kept) 0L else offer.size) // a download still to come takes its room first
                val short = if (s.plan.shortBy > 0) UpdateLogic.roundUpTenMb(s.plan.shortBy) else 0L
                spaceHint = SpaceHint(offer.tag, short, s.free, s.plan.needDrop, s.own.cache, s.plan.reserve)
                Health.log("update", "hint", "free=${s.free shr 20} MB need=${s.plan.needDrop shr 20} MB short=${short shr 20} MB cache=${s.own.cache shr 20} MB own=${s.own.total shr 20} MB")
                Io.main.post { for (l in listeners) l() }
            } catch (e: Exception) { Health.log("update", "hint-failed", e.toString().take(100)) } // only a hint
        }, "kestrel-update-hint").apply { isDaemon = true }.start()
    }

    /**
     * ND4 (owner 2026-11-27: "The app still crashes after update"): the FIRST start after an update died 13 to 34 s after the install in 27 of 27 updates since alpha75 (research/DG1_FIRST_RUN_AFTER_INSTALL.md section 4).
     * The installer's screen (a dialog) sits on top of this app's screen while Android replaces the app; Android kills the old process, then starts the app AGAIN behind the dialog to keep its screen showing, and ends
     * that new process when the install is done. The screen in front sets this hook so the app steps out of the way (moveTaskToBack) just before the installer's screen opens: nothing of it is behind the dialog, so
     * nothing is restarted and killed again; the person opens the new version from the launcher or the installer's Open button, once.
     */
    @Volatile var beforeInstallScreen: (() -> Unit)? = null

    /**
     * Called by [InstallResultReceiver] right AFTER the installer's screen was started (never before: an app that has already stepped back may not be allowed to start a screen from the background on Android 10,
     * and the update would wait for a confirmation that never appears). Half a second later the screen in front steps out of the way; by then the installer's dialog is on top and the person is looking at it.
     */
    fun stepOutOfTheWayOfTheInstaller() {
        val hook = beforeInstallScreen ?: return
        Handler(Looper.getMainLooper()).postDelayed({ try { hook() } catch (e: Throwable) { /* the installer screen is open and the update goes on */ } }, 500L)
    }

    /** What the system's installer says about this app's own install sessions (one short line; "none" when there is no session): a start while one is still active and committed is a start DURING the install. */
    fun sessionsLine(ctx: Context): String = try {
        val ss = ctx.applicationContext.packageManager.packageInstaller.mySessions
        if (ss.isEmpty()) "none" else ss.joinToString(" ") { "id=" + it.sessionId + " active=" + it.isActive + " committed=" + it.isCommitted + " progress=" + (it.progress * 100).toInt() + "%" }.take(160)
    } catch (e: Throwable) { "unknown" }

    /** UPD1: this build's install time (PackageInfo.lastUpdateTime, wall clock); 0 when unknown. */
    fun installedAt(ctx: Context): Long = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime } catch (e: Exception) { 0L }

    /** UPD1: this app's own install sessions as the core rule [InstallWait] reads them (committed, Android's progress). */
    fun sessionStates(ctx: Context): List<InstallWait.Session> = try {
        ctx.applicationContext.packageManager.packageInstaller.mySessions.map { InstallWait.Session(it.isCommitted, it.progress) }
    } catch (e: Throwable) { emptyList() }

    /**
     * UPD1: Android says this app's own update is installed (InstallResultReceiver STATUS_SUCCESS, and MY_PACKAGE_REPLACED as the second messenger, whichever comes first). On Android 10 it has just
     * stopped every copy of the app that was open during the install, so one notification says the new version is ready: once per build, only for an update this app installed itself
     * (`installing_code`, written by [install]), never while a screen of this process is open (it shows the new version anyway). A process started for this alone ends a few seconds later.
     */
    fun announceInstalled(ctx: Context, how: String) {
        val app = ctx.applicationContext
        val s = sp(app)
        val code = installedCode(app)
        // ours = this app asked for this build: `installing_code` (written by [install] since alpha148), or the offer it kept (an install started by an older build, which did not write it)
        val ours = s.getLong("installing_code", -1L) == code || s.getString("offer", null)?.let { offerFromJson(it) }?.versionCode == code
        if (code <= 0L || !ours || s.getLong("announced_code", -1L) == code) return
        s.edit().putLong("announced_code", code).apply()
        val screen = ProcessLife.uiAlive
        Health.log("life", "update-installed", "how=$how code=$code" + if (screen) " (a screen of the app is open: no notification)" else "")
        if (screen) return
        UpdateNotifier.installed(app, installedName(app))
        ProcessLife.maybeExit(5000)
    }

    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    @Volatile private var appCtx: Context? = null
    private var ready = false

    private const val DAY_MS = 24L * 3600 * 1000
    /** The GitHub API base of this repository; a test points it at a local server. */
    @Volatile internal var apiBase = "https://api.github.com/repos/tjshea90/Browser"
    const val ACTION_RESULT = "app.kestrel.browser.update.RESULT"

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("kestrel_update", Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.applicationContext.filesDir, "updates")

    fun installedCode(ctx: Context): Long = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode } catch (e: Exception) { 0L }
    fun installedName(ctx: Context): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }

    private fun set(ctx: Context?, phase: Phase, offer: UpdateOffer? = state.offer, done: Long = 0, total: Long = 0, message: String = "", checkedAt: Long = state.checkedAt) {
        state = State(phase, offer, done, total, message, checkedAt, state.installedName)
        Io.main.post { for (l in listeners) l() }
    }

    /** True while the user should be told about an update: a dot on the menu button. */
    fun pending(): Boolean = state.phase == Phase.AVAILABLE || state.phase == Phase.DOWNLOADING || state.phase == Phase.READY || state.phase == Phase.INSTALLING || state.phase == Phase.NEEDS_SPACE || state.phase == Phase.NEEDS_PERMISSION

    /** Restore what the last session knew (offer, last check) so the dot and the panel are right at once, without any network. */
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        sessionsLine(ctx).let { if (it != "none") Health.log("life", "install-sessions", it) }      // ND4: a session still active at the start of a process = the install is not finished yet
        hookEngine(ctx.applicationContext)
        val s = sp(ctx)
        val installed = installedCode(ctx)
        val offer = s.getString("offer", null)?.let { offerFromJson(it) }
        val checked = s.getLong("checked", 0L)
        state = State(Phase.IDLE, null, 0, 0, "", checked, installedName(ctx))
        if (offer != null && offer.versionCode > installed) {
            val f = File(dir(ctx), offer.apkName)
            val isReady = f.isFile && f.length() == offer.size && s.getString("verified", null) == offer.tag
            set(ctx, if (isReady) Phase.READY else Phase.AVAILABLE, offer, if (isReady) offer.size else 0, offer.size, checkedAt = checked)
        } else {
            if (offer != null) { cleanup(ctx); s.edit().remove("floor").remove("floor2").remove("refused_free").apply() } // the update was installed: drop the leftover APK and what we learned about this tablet's storage
            set(ctx, if (checked > 0) Phase.UP_TO_DATE else Phase.IDLE, null, checkedAt = checked)
        }
    }

    /** True while the process must stay alive for an update: a check or an install handshake is in flight (a download is counted by the download engine). */
    fun busy(): Boolean = state.phase == Phase.CHECKING || state.phase == Phase.INSTALLING || verifying.get() || installRunning.get()   // AUD8 A11: also while the file is hashed or handed over

    /** AUD8 A11: the downloaded file is being checked right now (seconds): the process waits for it instead of ending in the middle ([app.kestrel.browser.ProcessLife]). */
    fun verifyingNow(): Boolean = verifying.get()

    /** When this process last began an automatic look (a failed look is not repeated at once, see [AutoUpdate.RETRY_GAP_MS]). */
    @Volatile private var lastAutoTryAt = 0L   // in memory for speed; AUD5 (Muse X6) also kept in the update preferences so a process death does not forget the 30 minute pause after a failed look

    /**
     * Called when the app comes to the front (a launch, or a return after a while): a look at GitHub's releases when the last good one is older than [AutoUpdate.RELEASE_GAP_MS] (AUD1f: it was a day), only if enabled,
     * online, and nothing else is going on. A new release is then downloaded in the background by itself (Prefs.autoUpdateDownload, on by default since AUD1f).
     */
    fun maybeAutoCheck(ctx: Context, enabled: Boolean, online: Boolean) {
        if (!enabled || !online) return
        val p = state.phase
        if (p == Phase.CHECKING || p == Phase.DOWNLOADING || p == Phase.INSTALLING) return
        val now = System.currentTimeMillis()
        if (lastAutoTryAt == 0L) lastAutoTryAt = sp(ctx).getLong("auto_try", 0L)
        if (!AutoUpdate.due(state.checkedAt, lastAutoTryAt, now, AutoUpdate.RELEASE_GAP_MS)) return
        lastAutoTryAt = now
        sp(ctx).edit().putLong("auto_try", now).apply()
        check(ctx, manual = false)
    }

    /** DEBUG builds only: `adb shell setprop debug.kestrel.feed http://10.0.2.2:8000/releases.json` points the check at a local test feed (a releases LIST). */
    private fun debugFeed(ctx: Context): String? = debugProp(ctx, "debug.kestrel.feed")

    /** DEBUG builds only: `adb shell setprop debug.kestrel.engine http://10.0.2.2:8000/maven-metadata.xml` points the engine look at a local file. */
    private fun debugEngineFeed(ctx: Context): String? = debugProp(ctx, "debug.kestrel.engine")

    private fun debugProp(ctx: Context, name: String): String? {
        if ((ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return null
        return try {
            (Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as? String)?.takeIf { it.isNotBlank() }
        } catch (e: Throwable) { null }
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Kestrel-updater/1") // GitHub requires one; it names the app, nothing about the user or device
    }

    /** RVW3 SC6: the most bytes of one answer of the release API that are read (the real ones are a few hundred KB). */
    private const val MAX_ANSWER = 2_000_000
    private class RateLimited : IOException("rate limited")
    private class HttpError(val code: Int) : IOException("HTTP $code")

    /**
     * GET with the ETag we stored last time: a 304 answers from the stored body, so "nothing new" costs headers only on the metered link (and a 304 is not counted against GitHub's request limit).
     * null = 404 (a tag that has no release). Only a few small bodies are kept (the tag list and the newest releases).
     */
    private fun getCached(app: Context, url: String): String? {
        val s = sp(app)
        val key = java.security.MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }.take(12)
        val etag = s.getString("e.$key", null)
        val old = s.getString("b.$key", null)
        val c = open(url)
        c.setRequestProperty("Accept", "application/vnd.github+json")
        if (etag != null && old != null) c.setRequestProperty("If-None-Match", etag)
        try {
            when (val code = c.responseCode) {
                304 -> return old
                200 -> {
                    val text = c.inputStream.use { it.readCapped(MAX_ANSWER).toString(Charsets.UTF_8) }   // RVW3 SC6: bounded (the engine's own watch below is capped at 2 MB too)
                    val tag = c.getHeaderField("ETag")
                    if (tag != null && text.length < 300_000) {
                        val keys = (s.getString("cache_keys", "") ?: "").split(',').filter { it.isNotEmpty() && it != key }.toMutableList()
                        keys.add(key)
                        val ed = s.edit().putString("e.$key", tag).putString("b.$key", text)
                        while (keys.size > 12) { val drop = keys.removeAt(0); ed.remove("e.$drop").remove("b.$drop") }
                        ed.putString("cache_keys", keys.joinToString(",")).apply()
                    }
                    return text
                }
                404 -> return null
                403, 429 -> throw RateLimited()
                else -> throw HttpError(code)
            }
        } finally { c.disconnect() }
    }

    /**
     * The releases that can be the newest one of THIS app. GitHub's release list is NOT in date or version order (for this repository it is sorted by tag NAME: alpha9, alpha8, ... alpha2, alpha13,
     * alpha12, alpha11, alpha10), and this used to read only its first 8 entries - so from alpha10 on the newest release was never in them and every version said "up to date" (owner report X1).
     * Now: the tag list (small, ETag-cached), the newest few tags in natural version order, one conditional request per tag; if the tag list is unavailable, the whole list (100 per page).
     * Which release is offered is still decided by [UpdateLogic.choose] from the versionCode each release states, not by any order.
     */
    private fun fetchReleases(app: Context): List<Release> {
        val override = debugFeed(app)
        if (override != null) return parseReleases(getCached(app, override) ?: "[]")
        val prefix = Flavor.updateTagPrefix
        val tags = try {
            UpdateLogic.newestTags(UpdateLogic.tagsFromRefs(getCached(app, "$apiBase/git/matching-refs/tags/$prefix") ?: "[]"), prefix, 4)
        } catch (e: RateLimited) { throw e } catch (e: HttpError) { emptyList() }
        val out = ArrayList<Release>()
        for (t in tags) {
            val body = getCached(app, "$apiBase/releases/tags/$t") ?: continue
            out.addAll(parseReleases("[$body]"))
        }
        if (out.isNotEmpty()) return out
        return parseReleases(getCached(app, "$apiBase/releases?per_page=100") ?: "[]")
    }

    fun check(ctx: Context, manual: Boolean) {
        val p = state.phase
        if (p == Phase.CHECKING || p == Phase.DOWNLOADING || p == Phase.INSTALLING) return
        val app = ctx.applicationContext
        val before = state                          // AUD1f: an AUTOMATIC look that fails (hotspot asleep, GitHub busy) must not leave an error on the screen: the earlier state comes back and the next look tries again
        set(app, Phase.CHECKING)
        Thread({
            try {
                val s = sp(app)
                val installed = installedCode(app)
                val now = System.currentTimeMillis()
                // the browser engine's newest version: information only, so a failure here never fails the check
                try { checkEngine(app) } catch (e: Exception) { /* offline or Mozilla's server is slow: the stored answer stays */ }
                // recomputed from the releases against the code installed NOW (a stored answer goes stale when the app was updated or replaced by hand since)
                val offer = UpdateLogic.choose(fetchReleases(app), Flavor.updateTagPrefix, installed)
                s.edit().putString("offer", offer?.let { offerToJson(it) }).putLong("checked", now).apply()
                if (offer != null && offer.versionCode > installed) {
                    // a NEWER release than the file we hold (or are downloading): forget the old one
                    val heldTag = s.getString("job_tag", null)
                    if (heldTag != null && heldTag != offer.tag) { val id = jobId(app); if (id != 0L) { DownloadController.cancel(id); DownloadController.remove(id, true) }; s.edit().remove("job").remove("verified").remove("job_tag").apply(); cleanup(app) }
                    s.edit().putString("job_tag", offer.tag).apply()
                    val f = File(dir(app), offer.apkName)
                    val isReady = f.isFile && f.length() == offer.size && s.getString("verified", null) == offer.tag
                    set(app, if (isReady) Phase.READY else Phase.AVAILABLE, offer, if (isReady) offer.size else 0, offer.size, checkedAt = now)
                    val prefs = Prefs.get(app)
                    when {
                        isReady -> UpdateNotifier.ready(app, offer)
                        prefs.autoUpdateDownload -> download(app, auto = true)
                        !manual -> UpdateNotifier.available(app, offer)
                    }
                } else set(app, Phase.UP_TO_DATE, null, checkedAt = now)
            } catch (e: RateLimited) {
                failCheck(app, manual, before, "GitHub is limiting requests right now. Try again in a while.")
            } catch (e: HttpError) {
                failCheck(app, manual, before, "GitHub answered ${e.code}.")
            } catch (e: SSLException) {
                failCheck(app, manual, before, "Could not verify GitHub's security certificate. This tablet's certificate list may be too old. Open the release page in the browser instead.")
            } catch (e: IOException) {
                failCheck(app, manual, before, "No connection to GitHub.")
            } catch (e: Exception) {
                failCheck(app, manual, before, "The update check failed (${e.javaClass.simpleName}).")
            }
        }, "kestrel-update-check").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }.start()
    }

    // ------------------------------------------------------------------------------------------- the browser engine (Kestrel G): what Mozilla has published

    /** The newest engine version found by the last look ("161.0.20261110090000"), null before the first one. */
    fun engineNewest(ctx: Context): String? = sp(ctx).getString("engine_newest", null)

    /** True when Mozilla has published a newer engine than the one in this app (Kestrel G only). */
    fun engineIsNewer(ctx: Context): Boolean = EngineWatch.isNewer(Flavor.engineVersion, engineNewest(ctx))

    /** One conditional request to Mozilla's Maven metadata (a 304 costs headers only). */
    private fun checkEngine(app: Context) {
        val debugUrl = debugEngineFeed(app)
        val url = debugUrl ?: Flavor.engineMetaUrl
        if (url.isEmpty() || !(debugUrl != null || url.startsWith("https://") || url.startsWith("http://127.0.0.1"))) return // loopback only so the tests can use a local server
        val s = sp(app)
        val c = open(url)
        val etag = s.getString("engine_etag", null)
        if (etag != null && s.getString("engine_newest", null) != null) c.setRequestProperty("If-None-Match", etag)
        try {
            when (c.responseCode) {
                304 -> {}
                200 -> {
                    val text = c.inputStream.use { input -> val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var n: Int; var total = 0; while (input.read(buf).also { n = it } >= 0 && total < 2_000_000) { out.write(buf, 0, n); total += n }; out.toString("UTF-8") }
                    val newest = EngineWatch.newest(text)
                    if (newest != null) s.edit().putString("engine_newest", newest).putString("engine_etag", c.getHeaderField("ETag")).apply()
                }
                else -> {}
            }
        } finally { c.disconnect() }
    }

    /** The failure of a look: shown when the person asked for it ([manual]); an automatic look goes back to what the screen said before it and only writes a Diagnostics line. */
    private fun failCheck(ctx: Context, manual: Boolean, before: State, message: String) {
        if (manual) { fail(ctx, message); return }
        Health.log("update", "auto-look-failed", message.take(80))
        set(ctx, before.phase, before.offer, before.done, before.total, before.message, before.checkedAt)
    }

    private fun fail(ctx: Context, message: String) {
        val o = state.offer
        set(ctx, Phase.ERROR, o, message = message)
    }

    // ------------------------------------------------------------------------------------------- download (the download engine + service do the work)

    private fun jobId(ctx: Context): Long = sp(ctx).getLong("job", 0L)
    private val verifying = java.util.concurrent.atomic.AtomicBoolean(false)
    private val installRunning = java.util.concurrent.atomic.AtomicBoolean(false)   // AUD7 N5: held only while the install thread hands the file to Android
    private var syncHooked = false

    /**
     * Download the update through the app's one download engine (parallel segments, pause and resume, the foreground service with its wake and Wi-Fi locks: it keeps going with the
     * screen off and after the app is swiped away). [auto]: started by the app itself after a check (notification only, no sheet needed).
     */
    fun download(ctx: Context, auto: Boolean = false) {
        val offer = state.offer ?: return
        val p = state.phase
        if (p == Phase.DOWNLOADING || p == Phase.CHECKING || p == Phase.INSTALLING) return
        val app = ctx.applicationContext
        hookEngine(app)
        set(app, Phase.DOWNLOADING, offer, 0, offer.size)
        UpdateNotifier.clear(app) // the "update is available - tap to download it" notice has been answered
        Thread({
            try {
                // Before spending the hotspot's data: will Android's installer find room for this update once the file is here? (the same numbers its own check uses)
                val old = jobId(app)
                val oldView = if (old != 0L) DownloadController.allViews().firstOrNull { it.id == old } else null
                val reuse = oldView != null && oldView.name == offer.apkName && oldView.state != DlState.FAILED && oldView.state != DlState.CANCELED && oldView.state != DlState.COMPLETED
                // The owner's rule: TRY, whatever the numbers say (alpha18). Android is the only judge of whether an update fits: its refusal, if it comes, is explained after the fact. The figures
                // below only go to Diagnostics, as a hint for later.
                try { val sp0 = space(app, offer, null, pending = if (reuse) (offer.size - (oldView?.done ?: 0)).coerceAtLeast(0) else offer.size); Health.log("update", "download", "free after the download=${sp0.plan.free shr 20} MB, the update needs about ${sp0.plan.needDrop shr 20} MB free (Android keeps ${sp0.plan.reserve shr 20} MB of it)" + (if (sp0.plan.shortBy > 0) ", ${sp0.plan.shortBy shr 20} MB short; trying anyway" else "")) } catch (e: Exception) { /* a hint only */ }
                if (reuse) { DownloadController.resume(app, old); return@Thread } // paused or interrupted: continue where it stopped
                if (old != 0L) DownloadController.remove(old, true) // a finished / failed / cancelled one: forget it
                val src = Source(
                    url = offer.apkUrl, nameHint = offer.apkName, mime = "application/vnd.android.package-archive",
                    headers = mapOf("User-Agent" to "Kestrel-updater/1"), fetcher = 0,
                    meteredOk = true, // the owner's whole connection is a hotspot: he switched automatic updates on, or tapped Download himself
                    destKind = DEST_APP_PRIVATE,
                )
                DownloadController.enqueue(app, src) { id -> sp(app).edit().putLong("job", id).apply() }
            } catch (e: Exception) { fail(app, "The download could not start (${e.javaClass.simpleName}).") }
        }, "kestrel-update-download").apply { isDaemon = true }.start()
    }

    /** Follow the engine job: the sheet and the notifications show what the download engine reports. */
    private fun hookEngine(app: Context) {
        if (syncHooked) return
        syncHooked = true
        DownloadController.addListener { syncFromEngine(app) }
    }

    private fun syncFromEngine(app: Context) {
        val id = jobId(app)
        if (id == 0L) return
        val offer = state.offer ?: return
        val ph = state.phase
        if (ph == Phase.INSTALLING || ph == Phase.READY || ph == Phase.NEEDS_SPACE || ph == Phase.NEEDS_PERMISSION) return
        val v = DownloadController.allViews().firstOrNull { it.id == id } ?: return
        if (v.name != offer.apkName) return
        when (v.state) {
            DlState.QUEUED, DlState.STARTING, DlState.RUNNING, DlState.WAITING_NETWORK -> set(app, Phase.DOWNLOADING, offer, v.done, if (v.total > 0) v.total else offer.size)
            DlState.PAUSED_USER -> set(app, Phase.AVAILABLE, offer, v.done, offer.size)
            DlState.PAUSED_SYSTEM -> if (Prefs.get(app).autoUpdateDownload) DownloadController.resume(app, id) else set(app, Phase.AVAILABLE, offer, v.done, offer.size) // an interrupted download continues by itself
            DlState.VERIFYING -> set(app, Phase.DOWNLOADING, offer, v.total.coerceAtLeast(0), if (v.total > 0) v.total else offer.size)
            DlState.COMPLETED -> finishDownload(app, offer, id)
            DlState.FAILED -> { fail(app, Format.failure(v) + ". Tap Try again."); UpdateNotifier.failed(app, Format.failure(v)) }
            DlState.CANCELED -> set(app, Phase.AVAILABLE, offer, 0, offer.size)
            DlState.NEEDS_DECISION -> DownloadController.resume(app, id) // the owner asked for this download
        }
    }

    /** The engine wrote the whole file: check it against the checksum published with the release (off the UI thread: hashing 92 MB takes a few seconds). */
    private fun finishDownload(app: Context, offer: UpdateOffer, id: Long) {
        if (!verifying.compareAndSet(false, true)) return
        val worker = try { Thread({                                                  // AUD9 C3: made inside the try that gives the flag back (a thread that cannot be made held it for good)
            var ready = false
            try {
                val f = File(dir(app), offer.apkName)
                if (!f.isFile || (offer.size > 0 && f.length() != offer.size)) { fail(app, "The downloaded file is incomplete. Tap Try again."); DownloadController.remove(id, true); return@Thread }
                // AUD9 (K13): every release this project makes publishes the checksum (.github/scripts/publish-release.sh, and GitHub's own asset digest); a release without one is
                // not ours as made, so it is never installed unchecked (the signing key in signing/dev is public, so Android's same-certificate check alone is a weak backstop).
                if (offer.sha256 == null) {
                    DownloadController.remove(id, true)
                    fail(app, "This release has no published checksum, so it was not installed.")
                    return@Thread
                }
                val sum = sha256(f)
                if (sum != offer.sha256) {
                    DownloadController.remove(id, true)
                    fail(app, "The downloaded file does not match its published checksum, so it was deleted. Try again.")
                    UpdateNotifier.failed(app, "The file did not match its checksum")
                    return@Thread
                }
                sp(app).edit().putString("verified", offer.tag).apply()
                set(app, Phase.READY, offer, f.length(), f.length())
                ready = true
                // AUD9 C7: the notice, the profile fetch and the install by itself each go on when another one fails (a failed notice used to skip the other two)
                try { UpdateNotifier.ready(app, offer) } catch (e: Exception) { Health.log("update", "after-ready-failed", "notice " + e.javaClass.simpleName) }
                try { Thread({ ensureDm(app, offer) }, "kestrel-update-dm").apply { isDaemon = true }.start() } catch (t: Throwable) { Health.log("update", "after-ready-failed", "dm " + t.javaClass.simpleName) } // LAB6: the 7 KB start-up profile of this release, fetched while the network works (best effort)
                maybeInstallByItself(app)
            } catch (e: Exception) {   // AUD7 N5: a read error while hashing used to end this thread silently and leave the update stuck at "downloading"
                if (ready) Health.log("update", "after-ready-failed", e.javaClass.simpleName)   // AUD8 A7: the file IS checked and ready; a notice that failed must not turn it into an error
                else {
                    Health.log("update", "verify-failed", e.javaClass.simpleName)
                    fail(app, "The downloaded file could not be checked. Tap Try again.")
                }
            } finally { verifying.set(false) }
        }, "kestrel-update-verify").apply { isDaemon = true } } catch (t: Throwable) { verifying.set(false); Health.log("update", "verify-not-started", t.javaClass.simpleName); return }
        try { worker.start() } catch (t: Throwable) {   // AUD8 A7: no thread, no check: give the flag back so the next finished download is checked
            verifying.set(false)
            Health.log("update", "verify-not-started", t.javaClass.simpleName)
        }
    }

    /** Android 12+ may install an update without the confirmation when this app is its installer: let it, while nobody is looking at the app. Android 10 always asks (the notification carries that tap). */
    private fun maybeInstallByItself(app: Context) {
        if (Build.VERSION.SDK_INT < 31 || !Prefs.get(app).autoUpdateInstall || ProcessLife.uiVisible) return
        install(app)
    }

    /** Stop the download but keep what was fetched: Download continues from there. */
    fun pause() { val id = jobId(appCtx ?: return); if (id != 0L) DownloadController.pause(id) }

    fun discard(ctx: Context) {
        val offer = state.offer
        val id = jobId(ctx)
        if (id != 0L) { DownloadController.cancel(id); DownloadController.remove(id, true) }
        sp(ctx).edit().remove("verified").remove("job").apply()
        cleanup(ctx)
        if (offer != null) set(ctx, Phase.AVAILABLE, offer, 0, offer.size)
    }

    private fun cleanup(ctx: Context) { try { dir(ctx).listFiles()?.forEach { it.delete() } } catch (e: Exception) { /* ignore */ } }

    /**
     * Gives back everything in the update folder that nothing needs (AO4: "once the update is installed, delete the latest apk from storage"). While an update newer than the installed version is on
     * offer only its installer (and its half-written `.part`) stays; with nothing on offer (the update was installed, or the offer is gone) the folder is emptied and the download engine forgets its
     * finished job. A download or an install in flight owns the folder: nothing is touched then. Off the UI thread. Returns the bytes freed.
     */
    fun sweepFiles(ctx: Context): Long {
        val app = ctx.applicationContext
        var freed = 0L
        try {
            val ph = state.phase
            if (ph == Phase.DOWNLOADING || ph == Phase.INSTALLING) return 0L
            val offer = state.offer?.takeIf { it.versionCode > installedCode(app) }
            val keep = if (offer == null) emptySet() else setOf(offer.apkName, offer.apkName + ".part") + (offer.dmName?.let { setOf(it, "$it.part") } ?: emptySet())
            for (f in dir(app).listFiles() ?: emptyArray()) {
                if (f.name in keep) continue
                val n = f.length()
                if (f.delete()) freed += n
            }
            if (offer == null) {
                val id = jobId(app)
                if (id != 0L) { DownloadController.remove(id, true) }
                sp(app).edit().remove("job").remove("verified").apply()
            }
        } catch (e: Exception) { /* a tidy never breaks the updater */ }
        return freed
    }

    private fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun readAtMost(input: java.io.InputStream, max: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun dmOk(b: ByteArray, offer: UpdateOffer): Boolean = DexMetadata.isPlausible(b) && (offer.dmSha256 == null || sha256(b) == offer.dmSha256)

    /**
     * LAB6 (research/LAB5_PACKAGING.md, core/DexMetadata): the dex-metadata file of [offer]'s release, the start-up profile Android compiles WHILE INSTALLING. Found in the update folder when already fetched, else fetched now
     * (8 s to connect, 10 s to read, at most 1 MB). null for anything that is not a clean, checked file (a release without one, an Android version its format does not fit, a refusal in the last two weeks, no network, a wrong
     * checksum): the install is then exactly what it always was. Never throws.
     */
    @Synchronized internal fun ensureDm(app: Context, offer: UpdateOffer): File? {
        val name = offer.dmName ?: return null
        val url = offer.dmUrl ?: return null
        if (!DexMetadata.mayAttach(Build.VERSION.SDK_INT, sp(app).getLong("dm_refused_at", 0L), System.currentTimeMillis())) return null
        return try {
            val f = File(dir(app), name)
            if (f.isFile) {
                if (f.length() <= DexMetadata.MAX_BYTES && dmOk(f.readBytes(), offer)) return f     // AUD9 C7: the length first, so a damaged big file is never read whole
                f.delete()
            }
            if (offer.dmSize > DexMetadata.MAX_BYTES) return null
            val c = open(url).apply { connectTimeout = 8_000; readTimeout = 10_000 }
            val bytes: ByteArray? = try {
                if (c.responseCode == 200) c.inputStream.use { readAtMost(it, DexMetadata.MAX_BYTES) } else { Health.log("update", "dm", "not fetched: HTTP ${c.responseCode}"); null }
            } finally { c.disconnect() }
            if (bytes == null) return null
            if (!dmOk(bytes, offer)) { Health.log("update", "dm", "the fetched file failed our own checks (${bytes.size} bytes): not used"); return null }
            dir(app).mkdirs()
            val tmp = File(dir(app), "$name.part")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) { tmp.delete(); return null } }
            Health.log("update", "dm", "fetched $name (${bytes.size} bytes)")
            f
        } catch (e: Exception) {
            Health.log("update", "dm", "not fetched: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins -> val b = ByteArray(128 * 1024); while (true) { val n = ins.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    // ------------------------------------------------------------------------------------------- install

    /** Free space the installer can count on: what is free plus the caches the system may clear (installd clears every app's cache before it gives up). */
    /** The partition the installer works on. NOT [dir]: that folder only exists once a download has been made, and a missing folder answers 0 for its total and free space. */
    private fun dataRoot(ctx: Context): File = ctx.applicationContext.filesDir

    private fun freeForInstall(ctx: Context): Long = try {
        val sm = ctx.getSystemService(StorageManager::class.java)
        ctx.getSystemService(StorageStatsManager::class.java).getFreeBytes(sm.getUuidForPath(dataRoot(ctx)))
    } catch (e: Exception) { dataRoot(ctx).usableSpace }

    /**
     * What Android insists on keeping free AFTER the install: its own answer (free - StorageManager.getAllocatableBytes), else its rule min(5 % of the storage, 500 MiB) read from the two
     * `sys_storage_threshold_*` settings (research/ADB_FOR_THE_OWNER.md: Android 10 source, measured on the emulator). alpha8-alpha30 assumed a tenth of the storage (2.8 GB on the owner's tablet): wrong.
     */
    private fun reserveBytes(ctx: Context, free: Long): Long = app.kestrel.browser.diag.StorageInfo.reserveBytes(ctx, free)

    /** Bytes the installer unpacks from the APK: read from the file when we have it, else estimated from the libraries of the app that is installed now. */
    private fun nativeLibBytes(ctx: Context, apk: File?): Long {
        if (apk != null && apk.isFile) try {
            ZipFile(apk).use { z ->
                var sum = 0L
                val en = z.entries()
                while (en.hasMoreElements()) { val e = en.nextElement(); if (!e.isDirectory && e.name.startsWith("lib/")) sum += e.size.coerceAtLeast(0) }
                return sum
            }
        } catch (e: Exception) { /* fall through to the estimate */ }
        return try { File(ctx.applicationInfo.nativeLibraryDir).listFiles()?.sumOf { it.length() } ?: 0L } catch (e: Exception) { 0L }
    }

    /** [floorShort]: what Android's own refusals still ask for beyond our estimate (see [installNeedsSpace]). */
    private class Space(val plan: UpdateLogic.StoragePlan, val free: Long, val installed: Long, val floorShort: Long, val own: Own, val other: UpdateLogic.OtherWayPlan) {
        val shortBy: Long get() = maxOf(plan.shortBy, floorShort)
    }

    /** What an uninstall of THIS app hands back ([total]: package, unpacked libraries, optimised code, data, cache) and the cache part of it. Android's own figures for the package; 0 when it will not say. */
    private class Own(val total: Long, val cache: Long)

    private fun ownFootprint(ctx: Context): Own = app.kestrel.browser.diag.StorageInfo.ownFootprint(ctx).let { Own(it[0], it[1]) }

    /** [pending]: bytes of the update file that are still to be downloaded (not on the disk yet, but about to be). */
    private fun space(ctx: Context, offer: UpdateOffer, apk: File?, pending: Long = 0): Space {
        val apkBytes = if (apk != null && apk.isFile) apk.length() else offer.size.coerceAtLeast(0)
        val libs = nativeLibBytes(ctx, apk)
        val rawFree = freeForInstall(ctx)
        val free = (rawFree - pending).coerceAtLeast(0) // the download comes first and takes its room
        val plan = UpdateLogic.storagePlan(apkBytes, libs, free, reserveBytes(ctx, rawFree))
        val own = ownFootprint(ctx)
        val other = UpdateLogic.otherWayPlan(plan, own.total, apkBytes, fileKept = apk != null && apk.isFile)
        return Space(plan, rawFree, plan.installTakes, 0L, own, other) // (a floor learned from earlier refusals used to inflate the figure: gone, the number is only what Android's rule says)
    }

    private fun needSpace(ctx: Context, offer: UpdateOffer, sp: Space, fileKept: Boolean) {
        val short = UpdateLogic.roundUpTenMb(sp.shortBy).coerceAtLeast(10L shl 20)
        state = State(Phase.NEEDS_SPACE, offer, 0, 0, "", state.checkedAt, state.installedName, shortBy = short, freeNow = sp.free, fileKept = fileKept, installedBytes = sp.installed, reserveBytes = sp.plan.reserve,
            needInPlace = sp.plan.needDrop, ownBytes = sp.own.total, cacheBytes = sp.own.cache, otherFreeAfter = sp.other.freeAfter, otherNeed = sp.other.need)
        Io.main.post { for (l in listeners) l() }
    }

    /** The sheet opened (or the user came back from Storage settings): measure again, and drop the old "not enough space" the moment there is enough. */
    fun recheckSpace(ctx: Context) {
        if (state.phase != Phase.NEEDS_SPACE) return
        val offer = state.offer ?: return
        val app = ctx.applicationContext
        Thread({
            val apk = File(dir(app), offer.apkName)
            val kept = apk.isFile && sp(app).getString("verified", null) == offer.tag
            val partLen = jobId(app).let { id -> if (id == 0L) 0L else (DownloadController.allViews().firstOrNull { it.id == id }?.done ?: 0L) }
            val s = space(app, offer, if (kept) apk else null, pending = if (kept) 0 else (offer.size - partLen).coerceAtLeast(0))
            // Android itself refused at some amount of free space: the refusal stands until the free space has really grown since (the user made room), whatever our estimate says.
            val refusedAt = sp(app).getLong("refused_free", -1L)
            val grown = refusedAt < 0 || s.free > refusedAt + (100L shl 20)
            if (grown) { sp(app).edit().remove("refused_free").apply(); set(app, if (kept) Phase.READY else Phase.AVAILABLE, offer, if (kept) offer.size else partLen, offer.size) }
            else needSpace(app, offer, s, kept)
        }, "kestrel-update-space").apply { isDaemon = true }.start()
    }

    /** Hand the verified APK to Android's installer. Android asks the user to confirm and refuses anything not signed with this app's own certificate. */
    fun install(ctx: Context) {
        val offer = state.offer ?: return
        val app = ctx.applicationContext
        val apk = File(dir(app), offer.apkName)
        if (!apk.isFile) { fail(app, "The downloaded file is gone. Download it again."); return }
        if (!app.packageManager.canRequestPackageInstalls()) { set(app, Phase.NEEDS_PERMISSION, offer, offer.size, offer.size); return }
        if (!installRunning.compareAndSet(false, true)) return   // AUD7 N5: a second tap while the first install is still being handed over starts nothing (it used to abandon the first session)
        val worker = try { Thread({                                                  // AUD9 C3: made inside the try that gives the flag back
            var id = -1
            val pi = app.packageManager.packageInstaller
            try {
                // Will the installer find room? (staged copy + unpacked new version while the old one stays + its reserve). Too little: say how much, keep the file, start nothing.
                // No gate (alpha18): the installer is asked whatever our estimate says. Our own copy is only deleted early when the estimate says it fits that way; otherwise it stays for a retry.
                val sp0 = space(app, offer, apk)
                Health.log("update", "install", "free=${sp0.free shr 20} MB, the update needs about ${sp0.plan.needDrop shr 20} MB free (Android keeps ${sp0.plan.reserve shr 20} MB of it)" + (if (sp0.plan.shortBy > 0) ", ${sp0.plan.shortBy shr 20} MB short; asking the installer anyway" else ""))
                val dropOwnCopy = sp0.plan.fitsDropping && sp0.plan.shortBy <= 0 // only enough room if our own copy goes once the installer has its own
                // Sessions left over from earlier tries each still hold a full staged copy of the APK: give that space back first.
                for (old in pi.mySessions) try { pi.abandonSession(old.sessionId) } catch (e: Exception) { /* already gone */ }
                // LAB6: the start-up profile rides along so Android compiles the update while installing. AOT2 (owner 2026-12-11: "every new update fully compiles the app"): also when our own copy
                // has to go early for room (alpha143 went that way and its first run was not compiled: the engine took 7.4 s instead of about 1 s). The file is 4.5 KB and checked against the
                // release's own SHA-256; if Android ever refused it there, the retry finds our copy gone and says so (download again): rare, and cheaper than an uncompiled app until the idle job.
                val dm = ensureDm(app, offer)
                Health.log("update", "dm", if (dm != null) "attached ${dm.name} (${dm.length()} bytes) to the install" else "no file for this install")
                val dmWhy = when {                                                                   // AOT2: in the run's own note (a life line), so the next Diagnostics shows how the update was installed
                    dm != null -> "attached (${dm.length()} bytes): Android compiles the whole app while installing"
                    offer.dmName == null -> "none: the release has no profile file"
                    !DexMetadata.mayAttach(Build.VERSION.SDK_INT, sp(app).getLong("dm_refused_at", 0L), System.currentTimeMillis()) -> "none: Android refused one less than two weeks ago"
                    else -> "none: it could not be fetched or failed its checks"
                }
                Health.log("life", "install-start", "dm=$dmWhy" + if (dropOwnCopy) "; low storage: our own copy goes once the installer has its own" else "")
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    setSize(apk.length() + (dm?.length() ?: 0L))
                }
                id = pi.createSession(params)
                pi.openSession(id).use { session ->
                    session.openWrite("kestrel-update.apk", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out, 128 * 1024) }
                        session.fsync(out)
                    }
                    // Set BEFORE the write: whatever happens to the file from here on, an installer refusal that names it leads to the retry without it. A file that cannot be written at all is left out; the update goes on.
                    sp(app).edit().putBoolean("install_dm", dm != null).apply()
                    if (dm != null) try {
                        session.openWrite("kestrel-update.dm", 0, dm.length()).use { out -> dm.inputStream().use { it.copyTo(out, 16 * 1024) }; session.fsync(out) }   // named after the APK: Android pairs them by name
                    } catch (e: Exception) { Health.log("update", "dm", "the file could not be written into the session (${e.javaClass.simpleName}): the update goes on without it") }
                    if (dropOwnCopy) { apk.delete(); sp(app).edit().remove("verified").apply() } // frees one APK of room for the installer's own check
                    sp(app).edit().putLong("installing_code", offer.versionCode).apply()   // UPD1: the "installed, tap to open" notice is only for an update this app installed itself
                    val intent = Intent(app, InstallResultReceiver::class.java).setAction(ACTION_RESULT)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    session.commit(PendingIntent.getBroadcast(app, id, intent, flags).intentSender)
                }
            } catch (e: Exception) {
                if (id >= 0) try { pi.abandonSession(id) } catch (x: Exception) { /* ignore */ }
                val noRoom = e is IOException && (e.message?.contains("space", true) == true || e.message?.contains("ENOSPC", true) == true)
                if (noRoom) installNeedsSpace(app) else fail(app, "Could not start the installer (${e.javaClass.simpleName}: ${e.message?.take(80)}).")
            } finally { installRunning.set(false) }
        }, "kestrel-update-install").apply { isDaemon = true } } catch (t: Throwable) {
            installRunning.set(false)
            try { fail(app, "Could not start the installer (${t.javaClass.simpleName}). Tap Install again.") } catch (e: Throwable) { /* nothing more to do */ }
            return
        }
        try { set(app, Phase.INSTALLING, offer, offer.size, offer.size); worker.start() } catch (t: Throwable) {   // AUD8 A7: the install never started: the button must work again (the flag used to stay held for good)
            installRunning.set(false)
            try { fail(app, "Could not start the installer (${t.javaClass.simpleName}). Tap Install again.") } catch (e: Throwable) { /* nothing more to do */ }
        }
    }

    /**
     * From [InstallResultReceiver]: Android itself said INSTALL_FAILED_INSUFFICIENT_STORAGE (possibly although our estimate said there was room). Believe Android: remember
     * "it failed with this much allocatable space", ask for 150 MB MORE than that (a floor that only ever rises), keep the file for a retry.
     */
    fun installNeedsSpace(ctx: Context) {
        val offer = state.offer ?: return
        val app = ctx.applicationContext
        Thread({
            val now = freeForInstall(app)
            Health.log("update", "refused", "Android said INSUFFICIENT_STORAGE with ${now shr 20} MB free")
            sp(app).edit().putLong("refused_free", now).apply()
            val apk = File(dir(app), offer.apkName)
            val kept = apk.isFile
            val s0 = space(app, offer, if (kept) apk else null, pending = if (kept) 0 else offer.size)
            needSpace(app, offer, s0, kept)
        }, "kestrel-update-space").apply { isDaemon = true }.start()
    }

    /**
     * The other way (alpha18), for when Android will not install over the old version: the verified update is copied to the PUBLIC Downloads folder (it survives an uninstall), and the
     * caller then asks Android to uninstall this app ([uninstallSelf]); the owner taps the saved file afterwards. [done] runs on the main thread: (saved name, null) or (null, why not).
     */
    fun saveForManualInstall(ctx: Context, done: (String?, String?) -> Unit) {
        val offer = state.offer
        val app = ctx.applicationContext
        val apk = offer?.let { File(dir(app), it.apkName) }
        if (offer == null || apk == null || !apk.isFile) { done(null, "The update file is not downloaded yet: tap Try again first."); return }
        Thread({
            var sink: Sink? = null
            try {
                val s = MediaStoreSinks(app).create(offer.apkName, "application/vnd.android.package-archive", apk.length(), false)
                sink = s
                apk.inputStream().use { input -> val buf = ByteArray(256 * 1024); var pos = 0L; while (true) { val n = input.read(buf); if (n < 0) break; s.pwrite(pos, buf, 0, n); pos += n } }
                s.sync(); s.publish(); sink = null
                Io.main.post { done(s.displayName ?: offer.apkName, null) }
            } catch (e: Exception) {
                try { sink?.discard() } catch (x: Exception) { /* ignore */ }
                Io.main.post { done(null, "Could not save the update to Downloads (${e.message?.take(60) ?: e.javaClass.simpleName}).") }
            }
        }, "kestrel-update-save").apply { isDaemon = true }.start()
    }

    /** Opens Android's own "Uninstall this app?" screen for this app (the user confirms there). */
    fun uninstallSelf(ctx: Context) {
        val app = ctx.applicationContext
        try { app.startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + app.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: Exception) { fail(app, "Android would not open its uninstall screen. Open Settings, Apps, ${Flavor.title}, and tap Uninstall yourself; the update is saved in Downloads.") }
    }

    /** From [InstallResultReceiver]: Android reported how the installation went. */
    fun installFailed(ctx: Context, message: String?) {
        fail(ctx.applicationContext, "Android could not install the update: ${message ?: "unknown reason"}.")
    }

    /**
     * LAB6, from [InstallResultReceiver]: the installer's failure names the dex metadata. When the install that just failed carried the file, the FILE was refused, not the update: remember that (no file for
     * [DexMetadata.REFUSED_FOR_MS]) and install once more without it, a new session. false = no file was attached to that install (or this retry already happened): the failure is reported as it always was.
     */
    fun installRetryWithoutDm(ctx: Context): Boolean {
        val app = ctx.applicationContext
        val s = sp(app)
        if (!s.getBoolean("install_dm", false)) return false
        s.edit().putBoolean("install_dm", false).putLong("dm_refused_at", System.currentTimeMillis()).apply()
        Health.log("update", "dm", "the installer refused the dex metadata file: installing again without it, none for two weeks")
        install(app)
        return true
    }

    fun installCancelled(ctx: Context) {
        val o = state.offer ?: return
        val app = ctx.applicationContext
        val kept = File(dir(app), o.apkName).isFile
        set(app, if (kept) Phase.READY else Phase.AVAILABLE, o, if (kept) o.size else 0, o.size)
    }

    // ------------------------------------------------------------------------------------------- JSON

    internal fun parseReleases(json: String): List<Release> {
        val arr = JSONArray(json)
        val out = ArrayList<Release>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val assets = ArrayList<ReleaseAsset>()
            val aa = o.optJSONArray("assets")
            if (aa != null) for (j in 0 until aa.length()) {
                val a = aa.optJSONObject(j) ?: continue
                assets.add(ReleaseAsset(a.optString("name"), a.optString("browser_download_url"), a.optLong("size", -1), a.optString("digest").takeIf { it.isNotEmpty() && it != "null" }))
            }
            out.add(Release(o.optString("tag_name"), o.optString("name"), o.optString("body"), o.optBoolean("prerelease"), o.optBoolean("draft"), o.optString("html_url"), assets))
        }
        return out
    }

    private fun offerToJson(o: UpdateOffer): String = JSONObject()
        .put("tag", o.tag).put("vn", o.versionName).put("vc", o.versionCode).put("apk", o.apkName).put("url", o.apkUrl)
        .put("size", o.size).put("sha", o.sha256 ?: "").put("notes", o.notes).put("page", o.pageUrl)
        .put("dmn", o.dmName ?: "").put("dmu", o.dmUrl ?: "").put("dms", o.dmSize).put("dmh", o.dmSha256 ?: "").toString()

    private fun offerFromJson(s: String): UpdateOffer? = try {
        val j = JSONObject(s)
        UpdateOffer(j.getString("tag"), j.getString("vn"), j.getLong("vc"), j.getString("apk"), j.getString("url"), j.getLong("size"), j.optString("sha").takeIf { it.isNotEmpty() }, j.optString("notes"), j.optString("page"),
            j.optString("dmn").takeIf { it.isNotEmpty() }, j.optString("dmu").takeIf { it.isNotEmpty() }, j.optLong("dms", -1L), j.optString("dmh").takeIf { it.isNotEmpty() })
    } catch (e: Exception) { null }
}
