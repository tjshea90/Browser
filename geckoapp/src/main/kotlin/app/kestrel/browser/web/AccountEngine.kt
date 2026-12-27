package app.kestrel.browser.web

import android.content.Context
import app.kestrel.browser.GeckoEngine
import app.kestrel.browser.data.Accounts
import app.kestrel.browser.diag.Health
import org.mozilla.geckoview.GeckoPreferenceController

/** ACC1: what the engine has to be told about the added accounts. Does nothing at all while there are none. */
object AccountEngine {
    /** The engine keeps 3000 cookies for everything together and above 3300 drops those not used for 30 days, oldest first: an account that was not opened for a month could lose its sign-in. Room for each added account instead. */
    private const val COOKIES = 3000
    private const val COOKIES_EACH = 1000
    private const val COOKIES_MOST = 8000

    /** At the engine's start and whenever an account was added. Main thread. */
    fun cookieRoom(ctx: Context) {
        val n = Accounts.get(ctx).added.size
        if (n == 0) return
        try { GeckoPreferenceController.setGeckoPref("network.cookie.maxNumber", (COOKIES + n * COOKIES_EACH).coerceAtMost(COOKIES_MOST), GeckoPreferenceController.PREF_BRANCH_DEFAULT) }
        catch (e: Throwable) { Health.log("accounts", "cookie-room-failed", e.toString().take(80)) }
    }

    /** Deletes everything the engine holds for a removed account: cookies, storage, cache, permissions. Its sessions are closed. The engine gives no answer, so the id stays on the list until [wipePending] has run in another start. */
    fun wipe(ctx: Context, id: String) {
        try { GeckoEngine.runtime(ctx).storageController.clearDataForSessionContext(id); Health.log("accounts", "wiped", "") }
        catch (e: Throwable) { Health.log("accounts", "wipe-failed", e.toString().take(80)) }
    }

    private var done = false

    /** Once per process, a while after the start: accounts that were removed in an EARLIER run are deleted once more (that run may have ended in the middle) and then forgotten. */
    fun wipePending(ctx: Context) {
        if (done) return
        done = true
        val ids = atStart ?: return
        for (id in ids) wipe(ctx, id)
        Accounts.set(ctx, Accounts.get(ctx).wiped(ids))
    }

    private var atStart: List<String>? = null

    /** Remembers which removals are from an earlier run. Called when the saved tabs are restored. */
    fun started(ctx: Context) { if (atStart == null) atStart = Accounts.get(ctx).wiping.toList() }
}
