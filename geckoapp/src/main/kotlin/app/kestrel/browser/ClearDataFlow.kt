package app.kestrel.browser

import app.kestrel.core.clear.KeepSites
import app.kestrel.core.filter.Psl

/** What the engine is asked to clear: bits, so the flow does not depend on GeckoView's constants (the adapter maps them). */
object ClearKinds {
    const val SITE_DATA = 1      // cookies, local storage, IndexedDB, service workers, http logins
    const val PERMISSIONS = 2    // what sites were allowed / blocked
    const val CACHE = 4          // network cache + image cache
    const val EVERYTHING = 8     // the engine's own "clear all"
}

/** The engine side of clearing, one call per thing; [done] is called once, on any thread. */
interface SiteClearer {
    fun all(kinds: Int, done: () -> Unit)
    fun baseDomain(site: String, kinds: Int, done: () -> Unit)
}

/** What was kept last time and which suggested sites the person un-ticked (the Prefs of the app, or a fake). */
interface KeepStore { var kept: Set<String>; var off: Set<String> }

/**
 * CLR1 + CLR2: "Clear browsing data" with the sites to keep. The engine (GeckoView 160) can clear everything or the data of one registrable domain, not "everything except": so the sites that hold data
 * are listed (the engine's profile folder, the history, the bookmarks, the open tabs), the kept ones (with the sites that belong with them, [KeepSites.related]) are dropped from the list, and the rest are
 * cleared one by one. No site name is ever written to a log or a diagnostics line (only counts): the keep list says which sites the person is signed in to.
 * Private tabs are not part of this: their data lives only while they are open.
 */
class ClearDataFlow(
    private val store: KeepStore,
    private val clearer: SiteClearer,
    private val profile: () -> ProfileSites.Found,
    private val historyVisits: () -> Map<String, Int>,
    private val bookmarkHosts: () -> List<String>,
    private val openHosts: () -> List<String>,
    private val wipeHistory: () -> Unit,
    private val io: (() -> Unit) -> Unit,
    private val main: (() -> Unit) -> Unit,
    private val later: (Long, () -> Unit) -> Unit,
    private val psl: () -> Psl = { Psl.default },
    private val log: (String) -> Unit = {},
) {
    /** The list the panel shows (called on any thread; reads files, so [io] runs it). [done] gets the planner's choices. */
    fun loadSites(done: (List<KeepSites.Choice>) -> Unit) {
        val open = openHosts()
        io {
            val found = try { profile() } catch (e: Exception) { ProfileSites.Found(emptyList(), emptyList(), 0, false) }
            val visits = HashMap<String, Int>(historyVisits())
            for (h in open) visits[h] = (visits[h] ?: 0) + 1
            val ev = KeepSites.evidence(psl(), visits, bookmarkHosts(), found.cookies, found.storageFolders.flatMap { KeepSites.hostsOfStorageFolder(it) })
            val list = KeepSites.suggest(ev, store.kept, store.off)
            log("clear.list ${found.line()} shown=${list.size} ticked=${list.count { it.ticked }}")
            done(list)
        }
    }

    /** Runs the request; [done] gets the sentence to show (on the main thread). Call on the main thread. */
    fun perform(req: KeepSites.Request, done: (String) -> Unit) {
        if (req.nothing) { done("Nothing was ticked."); return }
        val (kept, off) = KeepSites.remember(store.kept, store.off, req.offered, req.keep)
        store.kept = kept; store.off = off
        val open = openHosts()
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        val said = ArrayList<String>()
        @Volatile var keptCount = 0
        fun finish() {
            if (!finished.compareAndSet(false, true)) return
            done("Cleared: " + said.joinToString(", ") + if (keptCount > 0) " (kept $keptCount ${if (keptCount == 1) "site" else "sites"})" else "")
        }
        // every engine call is counted before it starts; the planning itself holds one count until the last call has been counted, so the answer comes once, after the last engine call
        val pending = java.util.concurrent.atomic.AtomicInteger(1)
        fun step() { if (pending.decrementAndGet() <= 0) main { finish() } }
        fun begin(n: Int) { pending.addAndGet(n) }
        later(20_000) { main { finish() } } // an engine call that never answers must not keep the screen waiting

        val siteKinds = (if (req.siteData) ClearKinds.SITE_DATA else 0) or (if (req.permissions) ClearKinds.PERMISSIONS else 0)
        val siteWords = if (req.siteData && req.permissions) "cookies, site data and permissions" else if (req.siteData) "cookies and site data" else "site permissions"
        if (req.history && req.siteData && req.cache && req.permissions && !req.keepsSites) {
            begin(1); clearer.all(ClearKinds.EVERYTHING) { step() }
            said.add("history, cookies, site data, permissions and cached files")
            wipeHistory()
            step()
            return
        }
        if (req.history) { wipeHistory(); said.add("history") }
        if (siteKinds != 0) said.add(siteWords)
        if (req.cache) { begin(1); clearer.all(ClearKinds.CACHE) { step() }; said.add("cached files") }
        if (siteKinds != 0 && !req.keepsSites) {
            begin(1); clearer.all(siteKinds) { step() }
            step()
        } else if (siteKinds != 0) {
            io {
                val found = try { profile() } catch (e: Exception) { ProfileSites.Found(emptyList(), emptyList(), 0, false) }
                val hosts = LinkedHashSet<String>()
                hosts.addAll(KeepSites.hostsOf(found.storageFolders, found.cookies))
                hosts.addAll(historyVisits().keys)
                hosts.addAll(open)
                val protectedSites = KeepSites.protect(psl(), req.keep)
                val sites = KeepSites.sitesToClear(psl(), hosts, protectedSites)
                keptCount = req.keep.size
                log("clear.sites ${found.line()} cleared=${sites.size} kept=${req.keep.size} protected=${protectedSites.size}")
                main {
                    begin(sites.size)
                    for (s in sites) clearer.baseDomain(s, siteKinds) { step() }
                    step()
                }
            }
        } else {
            step()
        }
    }

    /** CLR1: "Clear browsing data when the app is closed" keeps the sites chosen last time (called on the main thread). */
    fun clearSiteDataKeepingSaved(done: () -> Unit) {
        val keep = store.kept
        if (keep.isEmpty()) { clearer.all(ClearKinds.EVERYTHING) { main { done() } }; return }
        val req = KeepSites.Request(history = false, siteData = true, cache = true, permissions = true, keep = keep, offered = emptySet())
        perform(req) { done() }
    }
}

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
