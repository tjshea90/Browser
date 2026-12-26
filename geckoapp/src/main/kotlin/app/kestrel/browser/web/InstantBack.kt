package app.kestrel.browser.web

import android.content.Context
import android.os.SystemClock
import app.kestrel.browser.GeckoEngine
import app.kestrel.browser.Io
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.Health
import org.mozilla.geckoview.GeckoPreferenceController
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * IB2 (owner message 2026-12-24T05:45Z: Back must bring up the last two pages at once, live, without downloading): starts the small built-in extension assets/kestrel-back, which lets the engine keep a page that still
 * had a request open when it was left (child2.sys.mjs says how; research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md says why). It is separate from Kestrel Shields so that a fault here can never touch the ad blocker.
 *
 * Never on the cold-start path: an extension that is on makes every start of the engine about 0.1 s longer (measured on the emulator). So it is started [DELAY_MS] after the first page of a run has loaded and switched off
 * again as soon as it has run: what it registered stays for the life of the process, and the next start of the engine finds it off. (A run that is killed between the two finds it on once, and switches it off.)
 * Follows the Instant Back switch in Settings; switching it off counts from the next start. A failure is only logged: pages are then kept or refused as before.
 */
object InstantBack {
    private const val ASSET_URI = "resource://android/assets/kestrel-back/"
    const val EXTENSION_ID = "back@kestrel.app"
    private const val DELAY_MS = 3_000L
    private const val PROOF = "kestrel.back.registered"   // set by parent.js once the engine has taken the page actor: without this proof the page's own script goes on stopping the loads (mode 1)

    @Volatile private var scheduled = false
    @Volatile private var line = "Instant Back helper: not started yet (it starts after the first page has loaded)"

    /** The helper runs in this process (it then does so until the process ends). */
    @Volatile private var running = false

    /** What Shields tells the pages (the 7th field of its answer): 0 = Instant Back is off, 1 = on, the page's own script stops its loads when a link is tapped, 2 = on, the helper does that for every way a page is left. */
    fun mode(on: Boolean): Int = if (!on) 0 else if (running) 2 else 1

    /** One line for Diagnostics. */
    fun statusLine(): String = line

    /** A page finished loading: the first call per process starts the timer, later calls do nothing. Main thread. */
    fun afterFirstPage(ctx: Context) {
        if (scheduled) return
        scheduled = true
        val app = ctx.applicationContext
        Io.main.postDelayed({ if (Prefs.get(app).instantBack) start(app) else line = "Instant Back helper: off (Settings)" }, DELAY_MS)
    }

    /** A Settings switch changed (any of them). Main thread. */
    fun settingsChanged(ctx: Context) {
        if (!scheduled) return
        if (Prefs.get(ctx).instantBack) start(ctx) else line = "Instant Back helper: off" + (if (running) " from the next start of Kestrel" else "") + " (Settings)"
    }

    private fun start(ctx: Context) {
        if (running) { line = "Instant Back helper: running"; return }
        val t0 = SystemClock.uptimeMillis()
        try {
            val controller = GeckoEngine.runtime(ctx).webExtensionController
            controller.ensureBuiltIn(ASSET_URI, EXTENSION_ID)
                .then { ext: WebExtension? -> if (ext != null && !ext.metaData.enabled) controller.enable(ext, WebExtensionController.EnableSource.APP) else GeckoResult.fromValue(ext) }
                .accept(
                    { ext ->
                        if (ext == null) { failed("the engine returned no extension"); return@accept }
                        controller.disable(ext, WebExtensionController.EnableSource.APP)
                        GeckoPreferenceController.getGeckoPref(PROOF).accept(
                            { p -> if (p?.value == true) started(ext, SystemClock.uptimeMillis() - t0) else failed("the engine did not take the page actor") },
                            { e -> failed(e.toString()) },
                        )
                    },
                    { e -> failed(e.toString()) },
                )
        } catch (e: Throwable) { failed(e.toString()) }
    }

    private fun started(ext: WebExtension, took: Long) {
        running = true
        line = "Instant Back helper: ${ext.metaData.version} running (started in $took ms, ${DELAY_MS / 1000} s after the first page)"
        Health.log("back", "helper", "v=${ext.metaData.version} took=${took}ms")
    }

    private fun failed(why: String) {
        line = "Instant Back helper: could not start (${why.take(100)}); pages are kept or refused as the engine decides"
        Health.log("back", "helper-failed", why.take(140))
    }
}
