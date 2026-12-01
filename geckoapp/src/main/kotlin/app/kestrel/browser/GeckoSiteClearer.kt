package app.kestrel.browser

import app.kestrel.core.clear.ClearKinds
import app.kestrel.core.clear.SiteClearer

/** The GeckoView side of [SiteClearer]: the flags of the engine's StorageController. A call that throws or fails still answers, so a screen never waits for it. */
class GeckoSiteClearer(private val storage: () -> org.mozilla.geckoview.StorageController) : SiteClearer {
    private fun flags(kinds: Int): Long {
        if (kinds and ClearKinds.EVERYTHING != 0) return org.mozilla.geckoview.StorageController.ClearFlags.ALL
        var out = 0L
        if (kinds and ClearKinds.SITE_DATA != 0) out = out or org.mozilla.geckoview.StorageController.ClearFlags.COOKIES or org.mozilla.geckoview.StorageController.ClearFlags.DOM_STORAGES or org.mozilla.geckoview.StorageController.ClearFlags.AUTH_SESSIONS
        if (kinds and ClearKinds.PERMISSIONS != 0) out = out or org.mozilla.geckoview.StorageController.ClearFlags.SITE_SETTINGS
        if (kinds and ClearKinds.CACHE != 0) out = out or org.mozilla.geckoview.StorageController.ClearFlags.ALL_CACHES
        return out
    }

    private fun run(done: () -> Unit, call: () -> org.mozilla.geckoview.GeckoResult<Void>) {
        try { call().accept({ done() }, { done() }) } catch (e: Throwable) { done() }
    }

    override fun all(kinds: Int, done: () -> Unit) = run(done) { storage().clearData(flags(kinds)) }
    override fun baseDomain(site: String, kinds: Int, done: () -> Unit) = run(done) { storage().clearDataFromBaseDomain(site, flags(kinds)) }
}
