package app.kestrel.core.account

/** One added account of a website: [id] = [AccountId] (its separate set of logins in the engine), [site] = the registrable domain it was added on, [name] = what the owner calls it. */
data class SiteAccount(val id: String, val site: String, val name: String)

/**
 * ACC1 (owner 2026-12-27: "see my accounts for this site by the names I gave them ... I can also add, rename and remove accounts there"): the list of added accounts. An immutable value: every change returns a new list, so
 * any thread may read it. The first account of a site (the ordinary login that was always there) is not in [added]: it has no id, only a name once a second account exists ([firstNames]).
 *
 * Stored as text in the app's private preferences ([encode]), one line each, tab-separated, '%' TAB LF CR escaped; a damaged line costs that line and nothing else. Names and sites are the owner's private data: they never go into a log,
 * the diagnostics or a file outside the app's own storage, except the backup file the owner makes.
 */
class SiteAccounts private constructor(
    /** In the order they were added: the list on the screen never changes its order by itself. */
    val added: List<SiteAccount>,
    /** site -> the name of its first account. */
    val firstNames: Map<String, String>,
    /** Accounts that were removed and whose data the engine was told to delete: told again at the next start (it gives no answer), then forgotten. Never used again. */
    val wiping: List<String>,
) {
    /** A line of the list on the screen: [id] null = the first account. */
    data class Line(val id: String?, val name: String)

    enum class Problem { EMPTY, TAKEN, FULL, UNKNOWN }

    class Change(val list: SiteAccounts, val problem: Problem? = null)

    val isEmpty: Boolean get() = added.isEmpty()

    fun byId(id: String?): SiteAccount? = if (id == null) null else added.firstOrNull { it.id == id }

    /** The added accounts of [site] (and of the sites that share one sign-in with it: an account added on google.com is there on youtube.com). */
    fun addedFor(site: String?): List<SiteAccount> { if (site == null || added.isEmpty()) return emptyList(); val f = SignInFamily.of(site); return added.filter { it.site in f } }

    fun firstName(site: String?): String { if (site != null) for (s in SignInFamily.of(site)) firstNames[s]?.let { return it }; return FIRST_NAME }

    /** The accounts of [site], the first one first. [current]: the account of the page in front: it is in the list even on a site it was not added on (a sign-in page reached from its own site). */
    fun linesFor(site: String?, current: String? = null): List<Line> {
        val l = ArrayList<Line>(); l.add(Line(null, firstName(site)))
        val a = addedFor(site)
        for (x in a) l.add(Line(x.id, x.name))
        if (current != null && a.none { it.id == current }) byId(current)?.let { l.add(Line(it.id, it.name)) }
        return l
    }

    /** The name the account button shows on a page of [site] in account [account]; null = no button (one account, the ordinary login: the address bar looks as it always did). */
    fun buttonName(site: String?, account: String?): String? = when {
        account != null -> byId(account)?.name ?: UNKNOWN_NAME
        site != null && addedFor(site).isNotEmpty() -> firstName(site)
        else -> null
    }

    /** A name to fill in for the next account of [site]: "Account 2", or the next number that is free. */
    fun suggestName(site: String): String { val used = linesFor(site).map { it.name.lowercase() }; var n = addedFor(site).size + 2; while ("account $n" in used) n++; return "Account $n" }

    /** Null = [raw] is a good name for this account of [site]. */
    fun nameProblem(site: String, id: String?, raw: String): Problem? {
        val n = cleanName(raw)
        return if (n.isEmpty()) Problem.EMPTY else if (linesFor(site).any { it.id != id && it.name.equals(n, ignoreCase = true) }) Problem.TAKEN else null
    }

    /** [firstName]: the name for the ordinary login, asked for when the first extra account of a site is added. */
    fun add(id: String, site: String, name: String, firstName: String? = null): Change {
        if (!AccountId.valid(id) || byId(id) != null || id in wiping || !validSite(site)) return Change(this, Problem.UNKNOWN)
        if (addedFor(site).size + 1 >= MAX_PER_SITE || added.size >= MAX_ALL) return Change(this, Problem.FULL)
        val n = cleanName(name); val first = if (firstName == null) firstName(site) else cleanName(firstName)
        if (n.isEmpty() || first.isEmpty()) return Change(this, Problem.EMPTY)
        if (n.equals(first, true) || addedFor(site).any { it.name.equals(n, true) || it.name.equals(first, true) }) return Change(this, Problem.TAKEN)
        return Change(SiteAccounts(added + SiteAccount(id, site, n), if (firstName != null) firstNames.filterKeys { it !in SignInFamily.of(site) } + (site to first) else firstNames, wiping))
    }

    fun rename(site: String, id: String?, name: String): Change {
        val home = if (id == null) site else byId(id)?.site ?: return Change(this, Problem.UNKNOWN)
        nameProblem(home, id, name)?.let { return Change(this, it) }
        val n = cleanName(name)
        return Change(if (id == null) SiteAccounts(added, firstNames.filterKeys { it !in SignInFamily.of(site) } + (site to n), wiping) else SiteAccounts(added.map { if (it.id == id) it.copy(name = n) else it }, firstNames, wiping))
    }

    /** The account is gone from the list at once and its id waits in [wiping]. A site left with its first account only has no names any more: it looks as it did before. */
    fun remove(id: String): SiteAccounts {
        val a = byId(id) ?: return this
        val left = added.filter { it.id != id }; val f = SignInFamily.of(a.site)
        return SiteAccounts(left, if (left.none { it.site in f }) firstNames.filterKeys { it !in f } else firstNames, wiping + id)
    }

    fun wiped(ids: Collection<String>): SiteAccounts = if (ids.isEmpty()) this else SiteAccounts(added, firstNames, wiping.filter { it !in ids })

    /** A saved tab names an account the list does not know (the list was lost, not the logins): it is taken in again under a neutral name, so its logins stay reachable. Not one that was removed. */
    fun adopt(id: String, site: String?): SiteAccounts {
        if (site == null || !validSite(site) || !AccountId.valid(id) || byId(id) != null || id in wiping || added.size >= MAX_ALL) return this
        return SiteAccounts(added + SiteAccount(id, site, suggestName(site)), firstNames, wiping)
    }

    /** Restores a backup: accounts that are not here yet are added (their logins are not in a backup: they start signed out); what is here keeps its place and its name. */
    fun merge(o: SiteAccounts): SiteAccounts {
        var r = this
        for (a in o.added) {
            if (r.byId(a.id) != null || a.id in r.wiping || r.addedFor(a.site).any { it.name.equals(a.name, true) }) continue
            val first = if (r.addedFor(a.site).isEmpty() && SignInFamily.of(a.site).none { it in r.firstNames }) o.firstName(a.site) else null
            r = r.add(a.id, a.site, a.name, first).list
        }
        return r
    }

    fun encode(): String {
        if (added.isEmpty() && wiping.isEmpty()) return ""
        return buildString {
            append(HEADER).append('\n')
            for (a in added) append("A\t").append(a.id).append('\t').append(esc(a.site)).append('\t').append(esc(a.name)).append('\n')
            for ((s, n) in firstNames) append("F\t").append(esc(s)).append('\t').append(esc(n)).append('\n')
            for (w in wiping) append("W\t").append(w).append('\n')
        }
    }

    companion object {
        const val FIRST_NAME = "Account 1"
        const val UNKNOWN_NAME = "Other account"
        const val MAX_NAME = 24
        /** The first account counts. */
        const val MAX_PER_SITE = 20
        const val MAX_ALL = 100
        private const val HEADER = "KACCOUNTS 1"

        val NONE = SiteAccounts(emptyList(), emptyMap(), emptyList())

        /** One line, no control or direction characters, no double spaces, at most [MAX_NAME] characters (a pair of code units is never cut in two). */
        fun cleanName(raw: String): String {
            val b = StringBuilder()
            for (c in raw) { if (c.isWhitespace() || c == '\u00a0') { if (b.isNotEmpty() && b.last() != ' ') b.append(' ') } else if (!c.isISOControl() && Character.getType(c) != Character.FORMAT.toInt()) b.append(c) }
            var s = b.toString().trim()
            if (s.length > MAX_NAME) { var n = MAX_NAME; if (Character.isHighSurrogate(s[n - 1])) n--; s = s.substring(0, n).trim() }
            return s
        }

        private fun validSite(s: String) = s.isNotEmpty() && s.length <= 253 && s.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }

        /** Never throws: [text] may be old, damaged or not ours at all. */
        fun decode(text: String?): SiteAccounts {
            if (text.isNullOrEmpty() || text.length > 200_000 || !text.startsWith(HEADER + "\n")) return NONE
            val a = ArrayList<SiteAccount>(); val f = LinkedHashMap<String, String>(); val w = LinkedHashSet<String>()
            for (l in text.split('\n').drop(1)) {
                val p = l.split('\t')
                when {
                    p[0] == "A" && p.size == 4 -> { val s = unesc(p[2]); val n = cleanName(unesc(p[3])); if (AccountId.valid(p[1]) && validSite(s) && a.size < MAX_ALL && a.none { it.id == p[1] }) a.add(SiteAccount(p[1], s, n.ifEmpty { UNKNOWN_NAME })) }
                    p[0] == "F" && p.size == 3 -> { val s = unesc(p[1]); val n = cleanName(unesc(p[2])); if (validSite(s) && n.isNotEmpty() && f.size < MAX_ALL) f[s] = n }
                    p[0] == "W" && p.size == 2 -> if (AccountId.valid(p[1]) && w.size < 1000) w.add(p[1])
                }
            }
            return SiteAccounts(a.filter { it.id !in w }, f, w.toList())
        }

        private fun esc(s: String) = s.replace("%", "%25").replace("\t", "%09").replace("\n", "%0A").replace("\r", "%0D")
        private fun unesc(s: String) = s.replace("%0D", "\r").replace("%0A", "\n").replace("%09", "\t").replace("%25", "%")
    }
}

/** Sites that share one sign-in (google.com and youtube.com ...): the groups the "keep these sites" list of Clear data already uses. */
object SignInFamily {
    fun of(site: String): Set<String> = app.kestrel.core.clear.KeepSites.related(site)
}
