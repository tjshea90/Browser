package app.kestrel.browser.net

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import app.kestrel.browser.GeckoEngine
import app.kestrel.browser.Io
import app.kestrel.browser.diag.Health
import app.kestrel.core.account.AccountId
import app.kestrel.core.download.FetchException
import org.mozilla.gecko.EventDispatcher
import org.mozilla.gecko.util.GeckoBundle
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * ACC1 (owner 2026-12-27: "Downloads and video saving from an account's tab must use that account's login"): GeckoView's own fetch can only use the ordinary login (or the private one). The small built-in extension
 * assets/kestrel-jar puts ONE marked request into an added account's context (jar1.sys.mjs says how). It is started by the first download from an added account and switched off again at once, like the Instant Back helper
 * (InstantBack.kt): what it registered stays until the process ends, the next start of the engine finds it off, and nobody who has no added account ever starts it.
 *
 * The rule: when the helper cannot do it, the download fails and says so. It never goes out with another account's login.
 * [EventDispatcher] and [GeckoBundle] are GeckoView internals like the ones GeckoEngine.speculativeConnect uses: a newer GeckoView that moves them fails to compile here.
 */
object AccountJar {
    private const val ASSET_URI = "resource://android/assets/kestrel-jar/"
    const val EXTENSION_ID = "jar@kestrel.app"
    const val MARK_HEADER = "X-Kestrel-Jar"
    private const val START_MS = 15_000L
    private const val ANSWER_MS = 10_000L

    private val rnd = SecureRandom()
    private val lock = Any()
    @Volatile private var running = false
    @Volatile private var line = "Account downloads helper: not needed so far"

    /** One line for Diagnostics (no name, no site, no id). */
    fun statusLine(): String = line

    /** Tells the engine that the next request marked with the returned word belongs to [account]. Blocks (worker threads only). */
    @Throws(FetchException::class)
    fun arm(ctx: Context, account: String): String {
        check(Looper.myLooper() != Looper.getMainLooper()) { "the main thread never waits for the engine" }
        if (!AccountId.valid(account)) throw FetchException(FetchException.Kind.PROTOCOL, "not an account")
        synchronized(lock) { if (!running) start(ctx) }
        val mark = ByteArray(16).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val msg = GeckoBundle(2).apply { putString("mark", mark); putString("context", AccountId.engineContext(account)) }
        val ok = try { EventDispatcher.getInstance().queryBoolean("Kestrel:Jar", msg).poll(ANSWER_MS) } catch (e: Throwable) { throw FetchException(FetchException.Kind.RESET, "the account's login could not be used", e) }
        if (ok != true) throw FetchException(FetchException.Kind.RESET, "the account's login could not be used")
        return mark
    }

    private fun start(ctx: Context) {
        val t0 = SystemClock.uptimeMillis(); val done = CountDownLatch(1); var why: String? = null
        Io.main.post {
            try {
                val controller = GeckoEngine.runtime(ctx).webExtensionController
                controller.ensureBuiltIn(ASSET_URI, EXTENSION_ID)
                    .then { ext: WebExtension? -> if (ext != null && !ext.metaData.enabled) controller.enable(ext, WebExtensionController.EnableSource.APP) else GeckoResult.fromValue(ext) }
                    .accept(
                        { ext -> if (ext == null) why = "the engine returned no extension" else controller.disable(ext, WebExtensionController.EnableSource.APP); done.countDown() },
                        { e -> why = e.toString(); done.countDown() },
                    )
            } catch (e: Throwable) { why = e.toString(); done.countDown() }
        }
        if (!done.await(START_MS, TimeUnit.MILLISECONDS)) why = "no answer in ${START_MS / 1000} s"
        why?.let {
            line = "Account downloads helper: could not start (${it.take(100)})"
            Health.log("accounts", "helper-failed", it.take(140))
            throw FetchException(FetchException.Kind.RESET, "the account's login could not be used")
        }
        running = true
        line = "Account downloads helper: running (started in ${SystemClock.uptimeMillis() - t0} ms by the first download from an added account)"
        Health.log("accounts", "helper", "took=${SystemClock.uptimeMillis() - t0}ms")
    }
}
