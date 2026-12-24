package app.kestrel.browser.web

import android.content.Context
import app.kestrel.browser.GeckoEngine
import app.kestrel.browser.Io
import app.kestrel.browser.data.Prefs
import app.kestrel.browser.diag.Health
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * IB2 (owner message 2026-12-24T05:45Z: Back must bring up the last two pages at once, live, without downloading): starts the small built-in extension assets/kestrel-back, which lets the engine keep a page that still
 * had a request open when it was left (child1.sys.mjs says how; research/IB2_INSTANT_BACK_TWO_PAGES_2026-12-24.md says why). It is separate from Kestrel Shields so that a fault here can never touch the ad blocker.
 *
 * Follows the Instant Back switch in Settings. The engine keeps a built-in extension between runs and starts it by itself, so only the very first run after an install or an update has work to do here; it is done
 * [DELAY_MS] after the first page has loaded, never on the cold-start path. A failure is only logged: pages are then kept or refused as before.
 */
object InstantBack {
    private const val ASSET_URI = "resource://android/assets/kestrel-back/"
    const val EXTENSION_ID = "back@kestrel.app"
    private const val DELAY_MS = 3_000L

    @Volatile private var scheduled = false
    @Volatile private var applied: Boolean? = null
    @Volatile private var line = "Instant Back helper: not started yet (it starts after the first page has loaded)"

    /** The helper runs in this process. */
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
        Io.main.postDelayed({ apply(app) }, DELAY_MS)
    }

    /** A Settings switch changed (any of them: only a change of Instant Back is passed on). Main thread. */
    fun settingsChanged(ctx: Context) {
        if (scheduled && applied != Prefs.get(ctx).instantBack) apply(ctx)
    }

    /** Starts or stops the helper. ([on] is given only by the emulator lab, which compares the two.) */
    internal fun apply(ctx: Context, on: Boolean = Prefs.get(ctx).instantBack) {
        applied = on
        if (!on) running = false
        try {
            val controller = GeckoEngine.runtime(ctx).webExtensionController
            if (on) controller.ensureBuiltIn(ASSET_URI, EXTENSION_ID).accept(
                { ext ->
                    if (ext == null) { failed("the engine returned no extension"); return@accept }
                    if (!ext.metaData.enabled) controller.enable(ext, WebExtensionController.EnableSource.APP)   // switched off earlier and on again now
                    running = applied == true
                    line = "Instant Back helper: ${ext.metaData.version} running"
                    Health.log("back", "helper", "v=${ext.metaData.version}")
                },
                { e -> failed(e.toString()) },
            ) else controller.list().accept(   // only an extension that is already there is stopped; nothing is installed just to be stopped
                { all ->
                    val ext: WebExtension? = all?.firstOrNull { it.id == EXTENSION_ID }
                    if (ext != null && ext.metaData.enabled) controller.disable(ext, WebExtensionController.EnableSource.APP)
                    line = "Instant Back helper: off (Settings)"
                },
                { e -> failed(e.toString()) },
            )
        } catch (e: Throwable) { failed(e.toString()) }
    }

    private fun failed(why: String) {
        running = false
        line = "Instant Back helper: could not start (${why.take(100)}); pages are kept or refused as the engine decides"
        Health.log("back", "helper-failed", why.take(140))
    }
}
