package app.kestrel.core.clear

import app.kestrel.core.filter.Psl
import java.net.URLDecoder
import java.util.Locale

/**
 * CLR1 (owner, 2026-11-28): "if i choose to delete cookies/cache/history etc, give me the option to save important data from sites i use most such as claude.ai, emails, sites with accounts I'm
 * logged into ... so i am not logged out when i clear cache and cookies" - the way Brave / Chrome do it ("important sites": you tick the sites to keep, everything else is cleared).
 * Pure Kotlin (no Android): the planning is tested on the JVM, the engine calls live in the Gecko app. research/CLEAR_DATA_KEEP_SITES.md has the reasoning.
 *
 * The engine (GeckoView 160) can clear everything, or the data of ONE registrable domain; it cannot clear "everything except". So the plan is: list every site that holds data, drop the kept ones,
 * clear the rest one registrable domain at a time ([sitesToClear]).
 */
object KeepSites {

    /** What one site looks like to the planner. Everything is a count or a flag: never a cookie value, never a page address beyond its host. */
    class Evidence(
        val site: String,
        /** Times a page of this site was opened (history). */
        val visits: Int = 0,
        val bookmarked: Boolean = false,
        /** A first-party cookie whose name looks like a sign-in (session, token, auth ...) that was set by this site. */
        val loginCookie: Boolean = false,
        /** The engine holds cookies or other site data (local storage, IndexedDB ...) for it. */
        val hasData: Boolean = false,
    )

    /** One row of the list the person sees. */
    class Choice(val site: String, val note: String, val ticked: Boolean, val score: Int)

    /** Cookie names that mean "this is the sign-in" for a site the person opened (a tracker's cookie never counts: see [suggest]). */
    private val LOGIN_NAME = Regex("""sess|auth|(^|[_.\-])(sid|ssid|token|jwt|login|logged|sso|remember|rememberme|access|refresh|identity|account)([_.\-]|$)""")

    /** True for the name of a cookie that carries a sign-in. */
    fun looksLikeLogin(cookieName: String): Boolean {
        val n = cookieName.lowercase(Locale.ROOT).removePrefix("__secure-").removePrefix("__host-")
        return n.isNotEmpty() && LOGIN_NAME.containsMatchIn(n)
    }

    /**
     * What the person typed or the engine reported -> the registrable domain it belongs to, in lower case:
     * "https://Mail.Google.com/inbox" -> "google.com", " Claude.AI " -> "claude.ai", ".example.co.uk" -> "example.co.uk". Null for nothing usable, an address that is not a site (about:, file:, a public suffix on its own).
     * IP literals and single-label names ("localhost") stay as they are: the engine can clear them by name.
     */
    fun siteOf(psl: Psl, input: String): String? {
        var s = input.trim().lowercase(Locale.ROOT)
        if (s.isEmpty() || s.length > 300) return null
        val scheme = s.indexOf("://")
        if (scheme >= 0) {
            val sch = s.substring(0, scheme)
            if (sch != "http" && sch != "https" && sch != "ftp" && sch != "ws" && sch != "wss") return null
            s = s.substring(scheme + 3)
        } else if (s.contains(':') && !s.startsWith("[")) {
            // "host:8080" is a host; "about:blank" / "file:..." / "mailto:..." is not
            val before = s.substringBefore(':')
            val port = s.substringAfter(':').substringBefore('/')
            if (port.isEmpty() || !port.all { it.isDigit() }) return null
            s = before + s.substring(before.length + 1 + port.length)
        }
        s = s.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
        if (s.startsWith("[")) return null // an IPv6 literal: no site to name
        s = s.substringBefore(':').trim('.')
        if (s.isEmpty() || s.any { it == ' ' || it == '\\' || it.code < 33 }) return null
        if (s.any { it.code > 127 } || s.contains('_')) return null
        if (!s.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
        return psl.siteOf(s)
    }

    /**
     * Sites that belong together for signing in: a login to one is held in the cookies of the others. Keeping one of a group keeps the group, otherwise "I kept Google and was still logged out of Gmail".
     * Small on purpose: only groups whose sign-in really spans domains.
     */
    private val GROUPS: List<Set<String>> = listOf(
        setOf("google.com", "youtube.com", "gstatic.com", "googleusercontent.com", "googleapis.com"),
        setOf("microsoft.com", "live.com", "office.com", "outlook.com", "microsoftonline.com", "office365.com", "sharepoint.com", "bing.com", "msn.com"),
        setOf("proton.me", "protonmail.com", "proton.ch", "protonvpn.com", "protonmail.ch"),
        setOf("claude.ai", "anthropic.com", "claude.com"),
        setOf("apple.com", "icloud.com"),
        setOf("yahoo.com", "aol.com", "yimg.com"),
        setOf("amazon.com", "amazon.ca", "amazon.co.uk", "amazon.de", "amazon.fr", "amazon.it", "amazon.es", "amazon.in", "amazon.co.jp", "amazon.com.au"),
        setOf("github.com", "githubusercontent.com", "githubassets.com"),
        setOf("facebook.com", "fb.com", "messenger.com", "instagram.com", "meta.com"),
        setOf("paypal.com", "paypalobjects.com"),
        setOf("dropbox.com", "dropboxstatic.com"),
        setOf("reddit.com", "redditmedia.com", "redditstatic.com"),
        setOf("x.com", "twitter.com", "twimg.com"),
        setOf("netflix.com", "nflxext.com"),
        setOf("spotify.com", "scdn.co"),
    )

    /** [site] and the sites that belong with it (always includes [site] itself). */
    fun related(site: String): Set<String> {
        for (g in GROUPS) if (site in g) return g
        return setOf(site)
    }

    /** Every site the person keeps, with the sites that belong with each one. */
    fun protect(psl: Psl, keep: Collection<String>): Set<String> {
        val out = HashSet<String>()
        for (k in keep) { val s = siteOf(psl, k) ?: continue; out.addAll(related(s)) }
        return out
    }

    /** Every registrable domain among [hosts] that is NOT protected: what the engine is asked to clear, one by one (sorted, no repeats). */
    fun sitesToClear(psl: Psl, hosts: Collection<String>, protectedSites: Set<String>): List<String> {
        val out = java.util.TreeSet<String>()
        for (h in hosts) { val s = siteOf(psl, h) ?: continue; if (s !in protectedSites) out.add(s) }
        return ArrayList(out)
    }

    /**
     * The list the person sees: the sites worth keeping first, ticked when they are probably a sign-in; then the other sites that hold data (unticked).
     * [kept] = what the person kept last time (ticked again, always at the top); [off] = sites the planner suggested before and the person un-ticked (never ticked by the planner again).
     * A site is ticked when: it was kept last time, OR a sign-in cookie was set by a site the person really opened, OR the person opens it a lot. At most [maxTicked] are ticked by the planner.
     */
    fun suggest(evidence: Collection<Evidence>, kept: Set<String>, off: Set<String>, maxShown: Int = 40, maxTicked: Int = 12): List<Choice> {
        class Row(val e: Evidence, val score: Int, val auto: Boolean, val note: String)
        val rows = ArrayList<Row>()
        val seen = HashSet<String>()
        for (e in evidence) {
            if (!seen.add(e.site)) continue
            val wasKept = e.site in kept
            val opened = e.visits > 0 || e.bookmarked
            val login = e.loginCookie && opened
            var score = 0
            if (wasKept) score += 100
            if (login) score += 40
            if (e.bookmarked) score += 10
            score += when { e.visits >= 20 -> 20; e.visits >= 5 -> 10; e.visits >= 2 -> 4; e.visits >= 1 -> 2; else -> 0 }
            if (e.hasData) score += 1
            if (score == 0 && !e.hasData) continue
            val auto = !wasKept && e.site !in off && (login || e.visits >= 15)
            val note = when {
                wasKept -> "Kept last time"
                login -> "You look signed in here"
                e.visits >= 15 -> "You open it often"
                e.bookmarked -> "Bookmarked"
                e.visits > 0 -> "Opened " + e.visits + (if (e.visits == 1) " time" else " times")
                else -> "Holds cookies or site data"
            }
            rows.add(Row(e, score, auto, note))
        }
        // the kept sites are never lost from the list, even when the engine shows no data for them any more
        for (k in kept) if (seen.add(k)) rows.add(Row(Evidence(k), 100, false, "Kept last time"))
        rows.sortWith(compareByDescending<Row> { it.score }.thenBy { it.e.site })
        val out = ArrayList<Choice>()
        var ticked = 0
        for (r in rows) {
            if (out.size >= maxShown && r.e.site !in kept) continue            // AH3 F14: a kept site that is not shown would not be in the request, and would be cleared
            val tick = r.e.site in kept || (r.auto && ticked < maxTicked)
            if (tick) ticked++
            out.add(Choice(r.e.site, r.note, tick, r.score))
        }
        return out
    }

    /** What the person asked to clear (the panel's four boxes) and which sites to keep (registrable domains, already normalised; [offered] = every site the list showed). */
    class Request(val history: Boolean, val siteData: Boolean, val cache: Boolean, val permissions: Boolean, val keep: Set<String>, val offered: Set<String>) {
        /** Nothing was ticked: there is nothing to do. */
        val nothing: Boolean get() = !history && !siteData && !cache && !permissions
        /** The sites are cleared one by one (the kept ones skipped) only when there is something to keep. */
        val keepsSites: Boolean get() = (siteData || permissions) && keep.isNotEmpty()
    }

    /**
     * What to remember after a clear: the sites kept now ([kept] = the ticked ones) and the sites the planner offered ticked that the person UN-ticked ([off]: never auto-ticked again).
     * [oldKept] / [oldOff] are what was stored before; [offered] is every site the list showed (a site the list did not show keeps its old state).
     */
    fun remember(oldKept: Set<String>, oldOff: Set<String>, offered: Set<String>, ticked: Set<String>): Pair<Set<String>, Set<String>> {
        val kept = LinkedHashSet<String>()
        for (k in oldKept) if (k !in offered) kept.add(k)
        kept.addAll(ticked)
        val off = LinkedHashSet<String>()
        for (o in oldOff) if (o !in ticked) off.add(o)
        for (o in offered) if (o !in ticked) off.add(o)
        // a site that was never ticked and never kept does not need to be remembered as "off": only the ones that were suggested ticked matter, and those are in [offered]; cap the memory
        val offCapped = off.toList().takeLast(300).toSet()
        return kept.toList().takeLast(200).toSet() to offCapped
    }

    /** The stored form of a set of sites (a comma list; sites are plain domain names so no escaping is needed). */
    fun encode(sites: Collection<String>): String = sites.joinToString(",")
    fun decode(text: String?): Set<String> = if (text.isNullOrBlank()) emptySet() else text.split(',').map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() && it.length < 120 }.toCollection(LinkedHashSet())

    /** One cookie of the engine's cookie store, as far as the planner needs it: who set it, its name, whether it lasts (survives the session) and whether it is a third-party cookie kept inside a page's partition. Never its value. */
    class CookieRow(val host: String, val name: String, val persistent: Boolean, val partitioned: Boolean)

    /** Every site the engine, the history, the bookmarks or the open tabs know, with what the planner needs to rank it ([suggest]). */
    fun evidence(psl: Psl, visitsByHost: Map<String, Int>, bookmarkedHosts: Collection<String>, cookies: Collection<CookieRow>, storageHosts: Collection<String>): List<Evidence> {
        class Acc { var visits = 0; var bookmarked = false; var login = false; var data = false }
        val by = HashMap<String, Acc>()
        fun acc(host: String): Acc? { val s = siteOf(psl, host) ?: return null; return by.getOrPut(s) { Acc() } }
        for ((h, n) in visitsByHost) acc(h)?.let { it.visits += n.coerceAtLeast(0) }
        for (h in bookmarkedHosts) acc(h)?.bookmarked = true
        for (c in cookies) {
            val h = hostOfCookie(c.host) ?: continue
            val a = acc(h) ?: continue
            a.data = true
            if (!c.partitioned && c.persistent && looksLikeLogin(c.name)) a.login = true
        }
        for (h in storageHosts) acc(h)?.data = true
        return by.map { (site, a) -> Evidence(site, visits = a.visits, bookmarked = a.bookmarked, loginCookie = a.login, hasData = a.data) }
    }

    /** The hosts the engine's own files name: storage folders and cookie rows (plus whatever the caller adds: history, tabs, permissions). */
    fun hostsOf(storageFolders: Collection<String>, cookies: Collection<CookieRow>): List<String> {
        val out = LinkedHashSet<String>()
        for (f in storageFolders) out.addAll(hostsOfStorageFolder(f))
        for (c in cookies) hostOfCookie(c.host)?.let { out.add(it) }
        return ArrayList(out)
    }

    // ---------------------------------------------------------------- reading what the engine keeps on disk

    /**
     * The hosts one folder of the engine's storage ("storage/default/<origin>") names: "https+++claude.ai" -> [claude.ai]; a third-party folder
     * "https+++www.google.com^partitionKey=%28https%2Cexample.com%29" names the embedded site AND the page it was embedded in -> [www.google.com, example.com]. Folders that are not web sites -> [].
     */
    fun hostsOfStorageFolder(name: String): List<String> {
        val caret = name.indexOf('^')
        val origin = if (caret >= 0) name.substring(0, caret) else name
        val out = ArrayList<String>(2)
        hostOfOrigin(origin)?.let { out.add(it) }
        if (caret >= 0) {
            val attrs = name.substring(caret + 1)
            for (part in attrs.split('&', '^')) {
                if (!part.startsWith("partitionKey=")) continue
                val key = try { URLDecoder.decode(part.removePrefix("partitionKey="), "UTF-8") } catch (e: Exception) { continue } // "(https,example.com)" or "(https,example.com,8080)"
                val inner = key.trim().removePrefix("(").removeSuffix(")").split(',')
                if (inner.size >= 2 && inner[1].isNotBlank()) out.add(inner[1].trim().lowercase(Locale.ROOT))
            }
        }
        return out
    }

    private fun hostOfOrigin(origin: String): String? {
        val sep = origin.indexOf("+++")
        if (sep <= 0) return null
        val scheme = origin.substring(0, sep)
        if (scheme != "http" && scheme != "https") return null
        var host = origin.substring(sep + 3).lowercase(Locale.ROOT)
        val plus = host.indexOf('+') // "localhost+8080": the port
        if (plus >= 0) host = host.substring(0, plus)
        if (host.isEmpty() || host.startsWith("[") || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
        return host
    }

    /** The host of a cookie row ("host" column): ".claude.ai" -> "claude.ai"; blank or a non-web value -> null. */
    fun hostOfCookie(raw: String): String? {
        val h = raw.trim().trim('.').lowercase(Locale.ROOT)
        if (h.isEmpty() || h.startsWith("[") || !h.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
        return h
    }
}
