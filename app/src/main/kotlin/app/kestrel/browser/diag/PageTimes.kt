package app.kestrel.browser.diag

import android.os.SystemClock

/**
 * The last page loads as THIS tablet saw them, for Diagnostics ("Page loads"): the site's host, milliseconds from the start of the navigation to the first paint and to the end of the load, how many
 * of the requests the Shields blocked, and how often the same host was loaded before (the first load of a heavy single-page app is the slow one; repeats show what the caches save).
 * Bounded (the last 14 loads), memory only, hosts only (never a path or a query), private tabs are not recorded. It exists because "very slow loading Proton Mail" cannot be fixed by guessing:
 * the owner copies the numbers from Diagnostics and the next change is made on them (research/GECKO_TUNING_2.md, "measure first").
 */
object PageTimes {
    private class Load(val host: String, val startedAt: Long, val nth: Int) {
        var paintMs = -1L
        var doneMs = -1L
        var blocked = 0
    }

    private const val KEEP = 14
    private val loads = ArrayList<Load>()
    private val open = HashMap<Any, Load>()
    private val late = HashMap<Any, Load>()   // loads that ended before their first paint was reported (a fast page paints after its load ended): the paint is still wanted
    private val seen = HashMap<String, Int>()
    private val loop = app.kestrel.core.livediag.LoopWatch()    // PERF12: the same site loaded again and again in one tab (a redirect chain, a page that reloads itself)

    /** LDR1: per tab, since when the person has had something to act on: the end of the last load, or the beginning of one that was cut short after it had painted (a tap in the middle of a load; a page that never
     *  painted gave nothing to tap, so slow redirects that never show a page still count as one run). Closed tabs leave it ([forget]). */
    private val since = HashMap<Any, Long>()

    private fun hostOf(url: String): String {
        val s = url.indexOf("://")
        if (s < 0) return ""
        val rest = url.substring(s + 3)
        val e = rest.indexOfAny(charArrayOf('/', '?', '#', ':'))
        return (if (e < 0) rest else rest.substring(0, e)).lowercase()
    }

    @Synchronized fun start(key: Any, url: String, priv: Boolean) {
        late.remove(key)
        if (priv) { open.remove(key); since.remove(key); return }
        val host = hostOf(url)
        if (host.isEmpty()) { open.remove(key); return }
        val n = (seen[host] ?: 0) + 1
        seen[host] = n
        if (seen.size > 200) seen.clear()
        val l = Load(host, SystemClock.elapsedRealtime(), n)
        val looping = loop.hit(key, host, l.startedAt, restedMs = l.startedAt - (open[key]?.startedAt ?: since[key] ?: l.startedAt))
        if (looping > 0) { Health.count("page.loop"); Health.log("page", "loop", "host=$host n=$looping secs=${loop.spanSeconds(key)} (the same site was loaded again and again in one tab: a redirect chain or a page that reloads itself)") }
        open[key] = l
        loads.add(l)
        while (loads.size > KEEP) loads.removeAt(0)
    }

    /** CF2-F2: a closed tab leaves the two maps and the loop watch (a key that is a Tab would otherwise keep the dead screen alive). Only diagnostic entries of a tab that no longer exists; the finished-loads list stays. */
    @Synchronized fun forget(key: Any) { open.remove(key); late.remove(key); since.remove(key); loop.forget(key) }

    @Synchronized fun paint(key: Any) {
        val l = open[key] ?: late[key] ?: return
        if (l.paintMs < 0) {
            l.paintMs = SystemClock.elapsedRealtime() - l.startedAt
            if (open[key] == null) { late.remove(key); Health.log("page", "painted", "host=${l.host} paint=${l.paintMs}ms (after the load ended)") }
        }
    }

    /** Returns how long the load took in ms (-1 for a load that was not timed: a private tab, a page without a host). */
    @Synchronized fun stop(key: Any, blocked: Int, ok: Boolean = true, cut: Boolean = false): Long {
        val l = open.remove(key) ?: return -1L
        if (l.doneMs < 0) l.doneMs = SystemClock.elapsedRealtime() - l.startedAt
        since[key] = if (ok || l.paintMs < 0) l.startedAt + l.doneMs else l.startedAt
        l.blocked = blocked
        if (l.paintMs < 0) { if (late.size >= 8) late.clear(); late[key] = l }
        // SOAK1: one line per finished load (the host only), so the emulator lab and a Diagnostics paste can tell slow pages from fast ones
        Health.log("page", "loaded", "host=${l.host} paint=${l.paintMs}ms done=${l.doneMs}ms blocked=$blocked visit=${l.nth} ok=$ok" + (if (!ok && cut) " cut=1" else ""))
        return l.doneMs
    }

    @Synchronized fun lines(): List<String> {
        if (loads.isEmpty()) return listOf("Page loads: (none yet; open a page)")
        val out = ArrayList<String>()
        out.add("Page loads (newest last; time from tap to first paint / to load finished):")
        val now = SystemClock.elapsedRealtime()
        for (l in loads) {
            val paint = if (l.paintMs >= 0) fmt(l.paintMs) else "-"
            val done = if (l.doneMs >= 0) fmt(l.doneMs) else "still loading (${fmt(now - l.startedAt)})"
            out.add("  ${l.host}  paint $paint, done $done, ${l.blocked} blocked" + if (l.nth > 1) ", visit #${l.nth}" else "")
        }
        return out
    }

    private fun fmt(ms: Long): String = if (ms < 10_000) "%.1f s".format(java.util.Locale.US, ms / 1000.0) else "${ms / 1000} s"
}
